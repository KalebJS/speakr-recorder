package dev.kalebjs.speakr.recorder.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kalebjs.speakr.recorder.App
import dev.kalebjs.speakr.recorder.MainViewModel
import dev.kalebjs.speakr.recorder.R
import dev.kalebjs.speakr.recorder.audio.RecorderService
import dev.kalebjs.speakr.recorder.audio.RecordingState
import dev.kalebjs.speakr.recorder.update.SelfUpdate
import dev.kalebjs.speakr.recorder.update.UpdateInfo
import dev.kalebjs.speakr.recorder.update.UpdatePhase
import dev.kalebjs.speakr.recorder.upload.UploadWorker
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordScreen(
    vm: MainViewModel,
    onOpenSettings: () -> Unit,
    onStartRecording: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Only structural recording state is read here. Elapsed, level, and
    // transcript are collected by the leaf composables that display them, so
    // a new waveform bar does not recompose the whole screen.
    val screenFlow = remember {
        App.recorder.state
            .map { it.toScreenState() }
            .distinctUntilChanged()
    }
    // Seed from the live state, not a default: on recreation (rotation) a
    // transient idle snapshot would reset the clock and dismiss the drawer.
    val initialScreen = remember { App.recorder.state.value.toScreenState() }
    val screen by screenFlow.collectAsStateWithLifecycle(initialScreen)
    val recording = screen.recording
    val paused = screen.paused
    val pendingPath = screen.pendingPath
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

    val updateInstalledMessage = stringResource(R.string.update_installed)
    val micBlockedMessage = stringResource(R.string.permission_mic_blocked)
    val openSettingsLabel = stringResource(R.string.action_open_settings)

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
                    scope.launch { snackbar.showSnackbar(updateInstalledMessage) }
                is UiEvent.MicPermissionBlocked -> scope.launch {
                    val result = snackbar.showSnackbar(
                        message = micBlockedMessage,
                        actionLabel = openSettingsLabel,
                        withDismissAction = true,
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) openAppSettings()
                }
            }
        }
    }

    var drawerOpen by rememberSaveable { mutableStateOf(false) }
    var queueOpen by rememberSaveable { mutableStateOf(false) }
    var transcriptOpen by rememberSaveable { mutableStateOf(false) }
    var timerSheetOpen by rememberSaveable { mutableStateOf(false) }
    var submitAfterStop by remember { mutableStateOf<List<Long>?>(null) }

    // The transcript page and timer sheet belong to the live session; hand the
    // screen back to the review flow once the recording ends.
    LaunchedEffect(recording) {
        if (!recording) {
            transcriptOpen = false
            timerSheetOpen = false
        }
    }

    // Open the submission drawer automatically when a recording finishes.
    LaunchedEffect(recording, pendingPath) {
        if (!recording && pendingPath != null) drawerOpen = true
        // One-tap stop-and-send from the paused state.
        val ids = submitAfterStop
        if (!recording && pendingPath != null && ids != null) {
            submitAfterStop = null
            vm.submit(pendingPath, ids)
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

    // Reset the clock when the recording is fully consumed (sent/discarded).
    // The waveform clears its own bar history on the same transition.
    LaunchedEffect(recording, pendingPath) {
        if (!recording && pendingPath == null) {
            App.recorder.resetClockAndLevel()
        }
    }

    Surface(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            MainLayout(
                recording = recording,
                paused = paused,
                timerActive = screen.timerActive,
                pendingPath = pendingPath,
                pendingCount = pendingCount,
                updateInfo = updateInfo,
                onPrimaryButton = {
                    when {
                        recording && !paused -> ContextCompat.startForegroundService(
                            App.context,
                            Intent(App.context, RecorderService::class.java)
                                .setAction(RecorderService.ACTION_PAUSE),
                        )
                        recording && paused -> ContextCompat.startForegroundService(
                            App.context,
                            Intent(App.context, RecorderService::class.java)
                                .setAction(RecorderService.ACTION_RESUME),
                        )
                        pendingPath != null -> ContextCompat.startForegroundService(
                            App.context,
                            Intent(App.context, RecorderService::class.java)
                                .setAction(RecorderService.ACTION_RESUME),
                        )
                        else -> onStartRecording()
                    }
                },
                onOpenSettings = onOpenSettings,
                onOpenDrawer = { drawerOpen = true },
                onOpenQueue = { queueOpen = true },
                onOpenTranscript = { transcriptOpen = true },
                onOpenTimer = { timerSheetOpen = true },
            )

            if (queueOpen) {
                QueueScreen(
                    vm = vm,
                    onMetered = onMetered,
                    onBack = { queueOpen = false },
                )
            }

            AnimatedVisibility(
                visible = transcriptOpen,
                enter = fadeIn() + slideInVertically(initialOffsetY = { it / 12 }),
                exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 12 }),
            ) {
                LiveTranscriptPage(
                    recording = recording,
                    paused = paused,
                    sessionPath = pendingPath,
                    onBack = { transcriptOpen = false },
                )
            }

            // Drawn last so it stays visible above the queue screen.
            SnackbarHost(
                hostState = snackbar,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp),
            )
        }

        if (drawerOpen) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { drawerOpen = false },
                sheetState = sheetState,
            ) {
                SubmissionDrawer(
                    recording = recording,
                    paused = paused,
                    uploading = uploading,
                    path = pendingPath,
                    tags = tags,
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
                                        .setAction(RecorderService.ACTION_STOP),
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
                                        .setAction(RecorderService.ACTION_ABORT),
                                )
                            } else {
                                vm.discard(p)
                            }
                            drawerOpen = false
                        }
                    },
                )
            }
        }

        if (timerSheetOpen) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { timerSheetOpen = false },
                sheetState = sheetState,
            ) {
                MeetingTimerSheet(
                    initialTotalSeconds = screen.timerTotalSeconds,
                    onSet = { seconds ->
                        setMeetingTimer(seconds)
                        timerSheetOpen = false
                    },
                    onCancelTimer = {
                        clearMeetingTimer()
                        timerSheetOpen = false
                    },
                )
            }
        }
    }

    // Non-blocking success overlay: green check pop, auto-fades, no clicks.
    AnimatedVisibility(
        visible = successFlash,
        enter = fadeIn() + scaleIn(initialScale = 0.6f),
        exit = fadeOut(),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().alpha(0.92f),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 36.dp, vertical = 24.dp),
            ) {
                Icon(
                    LucideIcons.check,
                    contentDescription = null,
                    modifier = Modifier.size(44.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.record_success),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    style = MaterialTheme.typography.titleMedium,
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
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp))
                    .padding(horizontal = 40.dp, vertical = 28.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(44.dp),
                    strokeWidth = 4.dp,
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.record_uploading),
                    style = MaterialTheme.typography.titleMedium,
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
            title = { Text(stringResource(R.string.metered_title)) },
            text = { Text(stringResource(R.string.metered_body)) },
            confirmButton = {
                TextButton(onClick = {
                    sendPromptPath = null
                    vm.confirmSendNow()
                }) {
                    Text(stringResource(R.string.metered_upload_now))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    sendPromptPath = null
                    vm.waitForWifi()
                }) {
                    Text(stringResource(R.string.metered_wait))
                }
            },
        )
    }

    // Failsafe alert when an upload fails permanently (or first failure).
    uploadFailure?.let { msg ->
        AlertDialog(
            onDismissRequest = { uploadFailure = null },
            title = { Text(stringResource(R.string.upload_failed_title)) },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { uploadFailure = null }) {
                    Text(stringResource(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    uploadFailure = null
                    UploadWorker.kick()
                }) {
                    Text(stringResource(R.string.action_retry_now))
                }
            },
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
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp))
                    .padding(horizontal = 40.dp, vertical = 28.dp),
            ) {
                CircularProgressIndicator(
                    progress = { updateProgress / 100f },
                    modifier = Modifier.size(44.dp),
                    strokeWidth = 4.dp,
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    when (updatePhase) {
                        UpdatePhase.DOWNLOADING ->
                            stringResource(R.string.update_downloading, updateProgress)
                        else -> stringResource(R.string.update_installing)
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }

    // Android blocked the install: this sideloaded app needs the per-app
    // "install unknown apps" grant before the system confirm dialog appears.
    if (needsUnknownSource) {
        AlertDialog(
            onDismissRequest = { SelfUpdate.clearUnknownSourceFlag() },
            title = { Text(stringResource(R.string.update_unknown_sources_title)) },
            text = { Text(stringResource(R.string.update_unknown_sources_body)) },
            confirmButton = {
                TextButton(onClick = {
                    SelfUpdate.clearUnknownSourceFlag()
                    runCatching {
                        val intent = Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                            .setData("package:${App.context.packageName}".toUri())
                        App.context.startActivity(intent)
                    }
                }) {
                    Text(stringResource(R.string.action_open_settings))
                }
            },
            dismissButton = {
                TextButton(onClick = { SelfUpdate.clearUnknownSourceFlag() }) {
                    Text(stringResource(R.string.action_not_now))
                }
            },
        )
    }
}

/** Structural state only; fast-changing fields are collected lower in the tree. */
private data class ScreenState(
    val recording: Boolean = false,
    val paused: Boolean = false,
    val pendingPath: String? = null,
    val timerActive: Boolean = false,
    val timerTotalSeconds: Long? = null,
)

private fun RecordingState.toScreenState() = ScreenState(
    recording = recording,
    paused = paused,
    pendingPath = pendingPath,
    timerActive = timerRemainingSeconds != null,
    timerTotalSeconds = timerTotalSeconds,
)

@Composable
private fun ElapsedText(modifier: Modifier = Modifier) {
    val elapsedFlow = remember {
        App.recorder.state
            .map { it.elapsedSeconds }
            .distinctUntilChanged()
    }
    val initialElapsed = remember { App.recorder.state.value.elapsedSeconds }
    val elapsed by elapsedFlow.collectAsStateWithLifecycle(initialElapsed)
    Text(
        text = formatElapsed(elapsed),
        style = MaterialTheme.typography.displayMedium,
        fontFamily = FontFamily.Monospace,
        modifier = modifier,
    )
}

@Composable
private fun MainLayout(
    recording: Boolean,
    paused: Boolean,
    timerActive: Boolean,
    pendingPath: String?,
    pendingCount: Int,
    updateInfo: UpdateInfo?,
    onPrimaryButton: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenTranscript: () -> Unit,
    onOpenTimer: () -> Unit,
) {
    val downloadingMessage = stringResource(R.string.record_update_downloading_toast)
    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(24.dp)) {
        val landscape = maxWidth > maxHeight
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (pendingCount > 0) {
                    AssistChip(
                        onClick = onOpenQueue,
                        label = {
                            Text(
                                pluralStringResource(
                                    R.plurals.record_pending_chip,
                                    pendingCount,
                                    pendingCount,
                                ),
                            )
                        },
                    )
                } else {
                    Spacer(Modifier.width(8.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (recording) {
                        IconButton(onClick = onOpenTimer) {
                            Icon(
                                LucideIcons.timer,
                                contentDescription = stringResource(R.string.cd_meeting_timer),
                                tint = if (timerActive) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            LucideIcons.settings,
                            contentDescription = stringResource(R.string.cd_open_settings),
                        )
                    }
                }
            }

            if (landscape) {
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        TimerRow(
                            recording = recording,
                            paused = paused,
                            timerActive = timerActive,
                            onOpenTimer = onOpenTimer,
                        )
                        Spacer(Modifier.height(24.dp))
                        LiveWaveform(
                            active = recording && !paused,
                            pendingPath = pendingPath,
                        )
                        LiveCaption(
                            visible = recording && !paused,
                            onOpenTranscript = onOpenTranscript,
                        )
                        UpdateBannerCard(
                            update = updateInfo,
                            onUpdate = {
                                UiEvents.emit(UiEvent.Toast(downloadingMessage))
                                SelfUpdate.downloadAndInstall()
                            },
                            onDismiss = { SelfUpdate.dismiss() },
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        RecordButton(
                            recording = recording && !paused,
                            paused = paused,
                            onClick = onPrimaryButton,
                        )
                        Spacer(Modifier.height(24.dp))
                        RecordStatus(
                            recording = recording,
                            paused = paused,
                            pendingPath = pendingPath,
                            pendingCount = pendingCount,
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    TimerRow(
                        recording = recording,
                        paused = paused,
                        timerActive = timerActive,
                        onOpenTimer = onOpenTimer,
                    )
                    Spacer(Modifier.height(32.dp))
                    LiveWaveform(
                        active = recording && !paused,
                        pendingPath = pendingPath,
                    )
                    LiveCaption(
                        visible = recording && !paused,
                        onOpenTranscript = onOpenTranscript,
                    )
                    UpdateBannerCard(
                        update = updateInfo,
                        onUpdate = {
                            UiEvents.emit(UiEvent.Toast(downloadingMessage))
                            SelfUpdate.downloadAndInstall()
                        },
                        onDismiss = { SelfUpdate.dismiss() },
                    )
                    RecordButton(
                        recording = recording && !paused,
                        paused = paused,
                        onClick = onPrimaryButton,
                    )
                    Spacer(Modifier.height(24.dp))
                    RecordStatus(
                        recording = recording,
                        paused = paused,
                        pendingPath = pendingPath,
                        pendingCount = pendingCount,
                    )
                }
            }

            if (recording || pendingPath != null) {
                DrawerHandle(
                    onClick = onOpenDrawer,
                    label = stringResource(
                        if (recording) {
                            R.string.record_drawer_tags
                        } else {
                            R.string.record_drawer_review
                        },
                    ),
                )
            } else {
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun TimerRow(
    recording: Boolean,
    paused: Boolean,
    timerActive: Boolean,
    onOpenTimer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (recording && !paused) {
                Box(
                    Modifier
                        .size(10.dp)
                        .background(MaterialTheme.colorScheme.error, CircleShape),
                )
                Spacer(Modifier.width(10.dp))
            }
            ElapsedText()
        }
        AnimatedVisibility(
            visible = timerActive,
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut(),
        ) {
            TimerCountdownChip(
                onClick = onOpenTimer,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

/** Live "24:31 left" pill; collects its own tick so the screen stays quiet. */
@Composable
private fun TimerCountdownChip(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val remainingFlow = remember {
        App.recorder.state
            .map { it.timerRemainingSeconds }
            .distinctUntilChanged()
    }
    val initialRemaining = remember { App.recorder.state.value.timerRemainingSeconds }
    val remaining by remainingFlow.collectAsStateWithLifecycle(initialRemaining)
    val seconds = remaining ?: return
    val label = stringResource(R.string.cd_timer_remaining, formatElapsed(seconds))
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { contentDescription = label },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                LucideIcons.timer,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.timer_remaining, formatElapsed(seconds)),
                style = MaterialTheme.typography.labelLarge,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

@Composable
private fun RecordStatus(
    recording: Boolean,
    paused: Boolean,
    pendingPath: String?,
    pendingCount: Int,
    modifier: Modifier = Modifier,
) {
    Text(
        text = when {
            recording && !paused -> stringResource(R.string.record_status_recording)
            recording && paused -> stringResource(R.string.record_status_paused)
            pendingPath != null -> stringResource(R.string.record_status_review)
            pendingCount > 0 -> pluralStringResource(
                R.plurals.record_status_queued,
                pendingCount,
                pendingCount,
            )
            else -> stringResource(R.string.record_tap_to_record)
        },
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
private fun DrawerHandle(onClick: () -> Unit, label: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                LucideIcons.chevronUp,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun UpdateBannerCard(update: UpdateInfo?, onUpdate: () -> Unit, onDismiss: () -> Unit) {
    AnimatedVisibility(
        visible = update != null,
        enter = fadeIn() + scaleIn(initialScale = 0.9f),
        exit = fadeOut(),
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(
                    R.string.record_update_available,
                    update?.tag?.removePrefix("v") ?: "",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onUpdate) {
                Text(stringResource(R.string.action_update))
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    LucideIcons.x,
                    contentDescription = stringResource(R.string.cd_dismiss_update),
                )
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
                "package:${ctx.packageName}".toUri(),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

private fun setMeetingTimer(seconds: Long) {
    ContextCompat.startForegroundService(
        App.context,
        Intent(App.context, RecorderService::class.java)
            .setAction(RecorderService.ACTION_SET_TIMER)
            .putExtra(RecorderService.EXTRA_TIMER_SECONDS, seconds),
    )
}

private fun clearMeetingTimer() {
    ContextCompat.startForegroundService(
        App.context,
        Intent(App.context, RecorderService::class.java)
            .setAction(RecorderService.ACTION_CLEAR_TIMER),
    )
}
