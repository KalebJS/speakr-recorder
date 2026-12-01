package dev.kalebjs.speakr.recorder.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kalebjs.speakr.recorder.App
import dev.kalebjs.speakr.recorder.MainViewModel
import dev.kalebjs.speakr.recorder.audio.RecorderService
import dev.kalebjs.speakr.recorder.update.SelfUpdate
import dev.kalebjs.speakr.recorder.update.UpdateInfo
import dev.kalebjs.speakr.recorder.update.UpdatePhase
import dev.kalebjs.speakr.recorder.upload.UploadWorker
import dev.kalebjs.speakr.recorder.data.PendingUpload
import dev.kalebjs.speakr.recorder.data.Tag
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import java.io.File
import kotlin.math.sqrt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordScreen(vm: MainViewModel, onOpenSettings: () -> Unit, onStartRecording: () -> Unit) {
    val recState by App.recorder.state.collectAsStateWithLifecycle()
    val recording = recState.recording
    val paused = recState.paused
    val elapsed = recState.elapsedSeconds
    val transcript = recState.transcript
    val pendingPath = recState.pendingPath
    val queue by App.queue.entries.collectAsStateWithLifecycle()
    val pendingCount = queue.size
    val uploading = vm.uploadingPath.value != null
    val onMetered = vm.onMetered.value
    val tags by App.tags.collectAsStateWithLifecycle()
    // Self-update state: banner info, download/install phase + progress,
    // unknown-source explainer.
    val updateState by SelfUpdate.state.collectAsStateWithLifecycle()
    val updateInfo = updateState.info
    val updatePhase = updateState.phase
    val updateProgress = updateState.progress
    val needsUnknownSource = updateState.needsUnknownSource

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var successFlash by remember { mutableStateOf(false) }
    var uploadFailure by remember { mutableStateOf<String?>(null) }
    var sendPromptPath by remember { mutableStateOf<String?>(null) }

    // One collector for every one-shot event. State (recording, queue, tags,
    // update progress) is collected from its StateFlow above.
    LaunchedEffect(Unit) {
        UiEvents.events.collect { event ->
            when (event) {
                is UiEvent.Toast -> scope.launch { snackbar.showSnackbar(event.message) }
                is UiEvent.Sent -> successFlash = true
                is UiEvent.UploadFailed -> uploadFailure = event.message
                is UiEvent.SendPrompt -> sendPromptPath = event.path
                is UiEvent.UpdateInstalled ->
                    scope.launch { snackbar.showSnackbar("Update installed") }
                is UiEvent.MicPermissionBlocked -> scope.launch {
                    val result = snackbar.showSnackbar(
                        message = "Microphone permission is blocked — enable it in Settings to record",
                        actionLabel = "Open settings",
                        withDismissAction = true,
                        duration = SnackbarDuration.Long
                    )
                    if (result == SnackbarResult.ActionPerformed) openAppSettings()
                }
            }
        }
    }

    var drawerOpen by remember { mutableStateOf(false) }
    var queueOpen by remember { mutableStateOf(false) }
    var submitAfterStop by remember { mutableStateOf<List<Long>?>(null) }

    // Open the submission drawer automatically when a recording finishes.
    LaunchedEffect(recording, pendingPath) {
        if (!recording && pendingPath != null) drawerOpen = true
        // One-tap stop-and-send from the paused state.
        if (!recording && pendingPath != null && submitAfterStop != null) {
            val path = pendingPath
            val ids = submitAfterStop
            submitAfterStop = null
            if (path != null && ids != null) vm.submit(path, ids)
        }
    }

    // A send parked for Wi-Fi is now a queue entry, not the review target —
    // dismiss the drawer instead of leaving it over a disabled Send button.
    LaunchedEffect(pendingPath, queue) {
        if (pendingPath == null && queue.any { it.wifiOnly }) drawerOpen = false
    }

    // Nothing left to send (sent, discarded, or a stale sheet): dismiss it
    // instead of leaving a disabled Send button on screen.
    LaunchedEffect(recording, pendingPath, uploading) {
        if (!recording && pendingPath == null && !uploading) drawerOpen = false
    }

    // The moment the network becomes unmetered, drain anything parked for Wi-Fi.
    LaunchedEffect(onMetered, queue) {
        if (!onMetered && queue.any { it.wifiOnly }) UploadWorker.kick()
    }

    // Auto-dismiss the success flash.
    LaunchedEffect(successFlash) {
        if (successFlash) {
            delay(1600)
            successFlash = false
        }
    }

    // Live level history for the waveform. Uses true PCM RMS fed by the capture
    // thread; only level changes append a bar, not every state update.
    val levels = remember { mutableStateListOf<Float>() }
    LaunchedEffect(recording, paused) {
        if (!recording || paused) return@LaunchedEffect
        App.recorder.state
            .map { it.level }
            .distinctUntilChanged()
            .collect { lvl ->
                // Perceptual boost: sqrt makes quiet speech visible.
                val norm = sqrt(lvl.coerceIn(0.0, 1.0)).coerceAtLeast(0.06)
                levels.add(norm.toFloat())
                while (levels.size > 48) levels.removeAt(0)
            }
    }
    // Clear bars + clock when the recording is fully consumed (sent/discarded).
    LaunchedEffect(recording, pendingPath) {
        if (!recording && pendingPath == null) {
            levels.clear()
            App.recorder.resetClockAndLevel()
        }
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            MainLayout(
                recording = recording,
                paused = paused,
                elapsed = elapsed,
                levels = levels,
                transcript = transcript,
                pendingPath = pendingPath,
                pendingCount = pendingCount,
                updateInfo = updateInfo,
                onStartRecording = {
                    when {
                        pendingPath != null -> {
                            // Continue the same session instead of blocking.
                            ContextCompat.startForegroundService(
                                App.context,
                                Intent(App.context, RecorderService::class.java)
                                    .setAction(RecorderService.ACTION_RESUME)
                            )
                        }
                        else -> onStartRecording()
                    }
                },
                onPrimaryButton = {
                    when {
                        recording && !paused -> ContextCompat.startForegroundService(
                            App.context,
                            Intent(App.context, RecorderService::class.java)
                                .setAction(RecorderService.ACTION_PAUSE)
                        )
                        recording && paused -> ContextCompat.startForegroundService(
                            App.context,
                            Intent(App.context, RecorderService::class.java)
                                .setAction(RecorderService.ACTION_RESUME)
                        )
                        pendingPath != null -> ContextCompat.startForegroundService(
                            App.context,
                            Intent(App.context, RecorderService::class.java)
                                .setAction(RecorderService.ACTION_RESUME)
                        )
                        else -> onStartRecording()
                    }
                },
                onStopForSend = {
                    // From paused, "stop to send" finishes the session and the
                    // drawer's Send becomes enabled.
                    ContextCompat.startForegroundService(
                        App.context,
                        Intent(App.context, RecorderService::class.java)
                            .setAction(RecorderService.ACTION_STOP)
                    )
                },
                onOpenSettings = onOpenSettings,
                onOpenDrawer = { drawerOpen = true },
                onOpenQueue = { queueOpen = true }
            )

            if (queueOpen) {
                QueueScreen(
                    vm = vm,
                    onMetered = onMetered,
                    onBack = { queueOpen = false }
                )
            }

            // Drawn last so it stays visible above the queue screen.
            SnackbarHost(
                hostState = snackbar,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp)
            )
        }

        if (drawerOpen) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { drawerOpen = false },
                sheetState = sheetState
            ) {
                SubmissionDrawer(
                    recording = recording,
                    paused = paused,
                    uploading = uploading,
                    path = pendingPath,
                    tags = tags,
                    elapsed = elapsed,
                    onSubmit = { ids ->
                        pendingPath?.let { p ->
                            if (!recording) {
                                App.sendArbiter.sendArmed = true
                                vm.submit(p, ids)
                            } else {
                                // Paused: finalize the session, then auto-send
                                // once the file is closed.
                                App.sendArbiter.sendArmed = true
                                submitAfterStop = ids
                                ContextCompat.startForegroundService(
                                    App.context,
                                    Intent(App.context, RecorderService::class.java)
                                        .setAction(RecorderService.ACTION_STOP)
                                )
                            }
                        }
                    },
                    onDiscard = {
                        pendingPath?.let { p ->
                            if (recording) {
                                // Paused: abort the session and drop the file.
                                ContextCompat.startForegroundService(
                                    App.context,
                                    Intent(App.context, RecorderService::class.java)
                                        .setAction(RecorderService.ACTION_ABORT)
                                )
                            } else {
                                vm.discard(p)
                            }
                            drawerOpen = false
                        }
                    },
                    onDismiss = { drawerOpen = false }
                )
            }
        }
    }

    // Non-blocking success overlay: green check pop, auto-fades, no clicks.
    AnimatedVisibility(
        visible = successFlash,
        enter = fadeIn() + scaleIn(initialScale = 0.6f),
        exit = fadeOut()
    ) {
        Box(
            modifier = Modifier.fillMaxSize().alpha(0.92f),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 36.dp, vertical = 24.dp)
            ) {
                Text("✓", fontSize = 44.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Sent to Speakr",
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }

    // Uploading overlay: dim + spinner card, non-clickable (blocks input).
    if (uploading) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.55f)
                .background(MaterialTheme.colorScheme.scrim)
                .blockTouches(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp))
                    .padding(horizontal = 40.dp, vertical = 28.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(44.dp),
                    strokeWidth = 4.dp
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    "Uploading to Speakr…",
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }

    // Metered-network prompt: upload now on mobile data, or hold for Wi-Fi.
    if (sendPromptPath != null) {
        AlertDialog(
            onDismissRequest = {
                sendPromptPath = null
                vm.cancelPrompt()
            },
            title = { Text("On mobile data") },
            text = { Text("Uploading now will use your phone's data connection. Wait for Wi-Fi instead? The recording stays queued and sends automatically.") },
            confirmButton = {
                TextButton(onClick = {
                    sendPromptPath = null
                    vm.confirmSendNow()
                }) {
                    Text("Upload now")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    sendPromptPath = null
                    vm.waitForWifi()
                }) {
                    Text("Wait for Wi-Fi")
                }
            }
        )
    }

    // Failsafe alert when an upload fails permanently (or first failure).
    uploadFailure?.let { msg ->
        AlertDialog(
            onDismissRequest = { uploadFailure = null },
            title = { Text("Upload failed") },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { uploadFailure = null }) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    uploadFailure = null
                    UploadWorker.kick()
                }) {
                    Text("Retry now")
                }
            }
        )
    }

    // Self-update: download/install progress overlay (same style as the
    // upload overlay), unknown-source explainer dialog, success flash.
    if (updatePhase == UpdatePhase.DOWNLOADING || updatePhase == UpdatePhase.INSTALLING) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.55f)
                .background(MaterialTheme.colorScheme.scrim)
                .blockTouches(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp))
                    .padding(horizontal = 40.dp, vertical = 28.dp)
            ) {
                CircularProgressIndicator(
                    progress = { updateProgress / 100f },
                    modifier = Modifier.size(44.dp),
                    strokeWidth = 4.dp
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    when (updatePhase) {
                        UpdatePhase.DOWNLOADING -> "Downloading update… $updateProgress%"
                        else -> "Installing update…"
                    },
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }

    // Android blocked the install: this sideloaded app needs the per-app
    // "install unknown apps" grant before the system confirm dialog appears.
    if (needsUnknownSource) {
        AlertDialog(
            onDismissRequest = { SelfUpdate.clearUnknownSourceFlag() },
            title = { Text("Allow the update to install") },
            text = {
                Text(
                    "Android blocks apps from installing other apps by default. " +
                        "To allow it:\n\n" +
                        "Settings → Apps → Speakr Recorder → Install unknown apps → " +
                        "Allow from this source.\n\n" +
                        "Then tap Update again — the download is kept and the " +
                        "install confirm dialog will appear."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    SelfUpdate.clearUnknownSourceFlag()
                    runCatching {
                        val intent = Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                            .setData(android.net.Uri.parse("package:${App.context.packageName}"))
                        App.context.startActivity(intent)
                    }
                }) {
                    Text("Open settings")
                }
            },
            dismissButton = {
                TextButton(onClick = { SelfUpdate.clearUnknownSourceFlag() }) {
                    Text("Not now")
                }
            }
        )
    }

}

@Composable
private fun MainLayout(
    recording: Boolean,
    paused: Boolean,
    elapsed: Long,
    levels: List<Float>,
    transcript: String,
    pendingPath: String?,
    pendingCount: Int,
    updateInfo: UpdateInfo?,
    onStartRecording: () -> Unit,
    onPrimaryButton: () -> Unit,
    onStopForSend: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenQueue: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (pendingCount > 0) {
                AssistChip(
                    onClick = onOpenQueue,
                    label = { Text("$pendingCount pending") }
                )
            } else {
                Spacer(Modifier.width(8.dp))
            }
            IconButton(onClick = onOpenSettings) {
                Text("⚙", fontSize = 22.sp)
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.weight(1f)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (recording && !paused) {
                    Box(
                        Modifier
                            .size(10.dp)
                            .background(MaterialTheme.colorScheme.error, CircleShape)
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    text = formatElapsed(elapsed),
                    style = MaterialTheme.typography.displayMedium,
                    fontFamily = FontFamily.Monospace
                )
            }
            Spacer(Modifier.height(32.dp))
            LiveWaveform(levels = levels, active = recording && !paused)
            LiveCaption(
                transcript = transcript,
                visible = recording && !paused
            )
            UpdateBannerCard(
                update = updateInfo,
                onUpdate = {
                    UiEvents.emit(UiEvent.Toast("Downloading update…"))
                    SelfUpdate.downloadAndInstall()
                },
                onDismiss = { SelfUpdate.dismiss() }
            )
            Spacer(Modifier.height(48.dp))
            RecordButton(
                recording = recording && !paused,
                paused = paused,
                onClick = onPrimaryButton
            )
            Spacer(Modifier.height(24.dp))
            Text(
                text = when {
                    recording && !paused -> "Recording — tap to pause"
                    recording && paused -> "Paused — tap to resume"
                    pendingPath != null -> "Tap ▲ to send, or resume"
                    pendingCount > 0 -> "$pendingCount queued — tap to review"
                    else -> "Tap to record"
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (recording || pendingPath != null) {
            DrawerHandle(onClick = onOpenDrawer, label = if (recording) "Tags & send" else "Review recording")
        } else {
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun DrawerHandle(onClick: () -> Unit, label: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("▲", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun UpdateBannerCard(
    update: UpdateInfo?,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(
        visible = update != null,
        enter = fadeIn() + scaleIn(initialScale = 0.9f),
        exit = fadeOut()
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Update available — ${update?.tag?.removePrefix("v") ?: ""}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onUpdate) {
                Text("Update")
            }
            TextButton(onClick = onDismiss) {
                Text("✕")
            }
        }
    }
}

private fun openAppSettings() {
    runCatching {
        val ctx = App.context
        ctx.startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${ctx.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
