package dev.kalebjs.speakr.recorder

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.kalebjs.speakr.recorder.ai.AiSetupController
import dev.kalebjs.speakr.recorder.audio.RecorderService
import dev.kalebjs.speakr.recorder.data.PendingUpload
import dev.kalebjs.speakr.recorder.data.Settings
import dev.kalebjs.speakr.recorder.net.NetworkMonitor
import dev.kalebjs.speakr.recorder.net.SpeakrApi
import dev.kalebjs.speakr.recorder.net.SpeakrException
import dev.kalebjs.speakr.recorder.ui.RecordScreen
import dev.kalebjs.speakr.recorder.ui.SetupScreen
import dev.kalebjs.speakr.recorder.ui.SpeakrTheme
import dev.kalebjs.speakr.recorder.ui.UiEvent
import dev.kalebjs.speakr.recorder.ui.UiEvents
import dev.kalebjs.speakr.recorder.update.SelfUpdate
import dev.kalebjs.speakr.recorder.upload.UploadWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Interval between foreground update checks (~6 hours). */
private const val UPDATE_CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000

class MainViewModel : ViewModel() {
    var testing = mutableStateOf(false)
    var testResult = mutableStateOf<String?>(null)
    var testError = mutableStateOf<String?>(null)
    var tagsLoading = mutableStateOf(false)
    var uploadingPath = mutableStateOf<String?>(null)

    /** Live "on mobile data" flag, observed by the send prompt and queue. */
    var onMetered = mutableStateOf(false)

    init {
        viewModelScope.launch {
            NetworkMonitor.observe(App.context).collect { onMetered.value = it }
        }
    }

    /** Manual send from the queue screen: prompt on metered, else upload. */
    fun sendFromQueue(path: String) {
        viewModelScope.launch {
            val tagIds = withContext(Dispatchers.IO) {
                if (!File(path).exists()) {
                    App.queue.remove(path)
                    return@withContext null
                }
                App.queue.snapshot().firstOrNull { it.path == path }?.tagIds ?: emptyList()
            }
            tagIds?.let { submit(path, it) }
        }
    }

    fun testConnection(url: String, token: String) {
        testing.value = true
        testError.value = null
        testResult.value = null
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val name = SpeakrApi(url.trimEnd('/'), token.trim()).me()
                withContext(Dispatchers.Main) {
                    testResult.value = App.context.getString(R.string.setup_connected, name)
                    testing.value = false
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    testError.value = e.message ?: App.context.getString(R.string.setup_connection_failed)
                    testing.value = false
                }
            }
        }
    }

    fun refreshTags() {
        if (!App.settings.isConfigured) return
        tagsLoading.value = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val t = SpeakrApi(App.settings.serverUrl, App.settings.apiToken).tags()
                App.saveTagsCache(t)
            } catch (_: Exception) {
                // keep cached tags
            } finally {
                withContext(Dispatchers.Main) { tagsLoading.value = false }
            }
        }
    }

    /**
     * Model catalog and connection-test state for the setup screen. Lazy so it
     * can capture [viewModelScope] without touching it during construction.
     */
    val aiSetup: AiSetupController by lazy { AiSetupController(viewModelScope) }

    fun submit(path: String, tagIds: List<Long>, forceNow: Boolean = false) {
        if (uploadingPath.value != null) return
        // Any submit settles the drawer's armed send: the finalize path has
        // either already run (paused flow) or never will.
        App.sendArbiter.sendArmed = false
        // Metered-network gate: on mobile data, ask before spending it.
        if (!forceNow && NetworkMonitor.isMetered(App.context)) {
            pendingSend = PendingSend(path, tagIds)
            UiEvents.emit(UiEvent.SendPrompt(path))
            return
        }
        doSubmit(path, tagIds)
    }

    private var pendingSend: PendingSend? = null

    private data class PendingSend(val path: String, val tagIds: List<Long>)

    /** Prompt dismissed without choosing: the recording stays reviewable. */
    fun cancelPrompt() {
        pendingSend = null
    }

    /** User chose "Upload now" on mobile data. */
    fun confirmSendNow() {
        val p = pendingSend ?: return
        pendingSend = null
        doSubmit(p.path, p.tagIds)
    }

    /** User chose "Wait for Wi-Fi": re-queue with the wifiOnly flag. */
    fun waitForWifi() {
        val p = pendingSend ?: return
        pendingSend = null
        viewModelScope.launch(Dispatchers.IO) {
            val entry = App.queue.snapshot().firstOrNull { it.path == p.path }
            if (entry != null) {
                App.queue.update(
                    entry.copy(
                        tagIds = p.tagIds,
                        wifiOnly = true,
                        holdForReview = false,
                        abandoned = false,
                        attempts = 0,
                    ),
                )
            } else {
                App.queue.enqueue(
                    PendingUpload(path = p.path, tagIds = p.tagIds, wifiOnly = true),
                )
            }
            UiEvents.emit(UiEvent.Toast(App.context.getString(R.string.upload_waiting_for_wifi)))
            // Only this file's review target is consumed, not a newer session's.
            App.recorder.clearSessionPath(p.path)
        }
    }

    private fun doSubmit(path: String, tagIds: List<Long>) {
        if (uploadingPath.value != null) return
        // One sender at a time: the worker may already own this file.
        if (!App.sendArbiter.claim(path)) {
            UiEvents.emit(UiEvent.Toast(App.context.getString(R.string.upload_already_sending)))
            return
        }
        uploadingPath.value = path
        viewModelScope.launch(Dispatchers.IO) {
            try {
                // Attach tags to the queued entry (or create one), then send inline
                // for immediate feedback. Queue + backoff still covers retries.
                val entry = App.queue.snapshot().firstOrNull { it.path == path }
                if (entry != null) {
                    App.queue.update(
                        entry.copy(
                            tagIds = tagIds,
                            wifiOnly = false,
                            holdForReview = false,
                            abandoned = false,
                            attempts = 0,
                        ),
                    )
                } else {
                    App.queue.enqueue(
                        PendingUpload(path = path, tagIds = tagIds),
                    )
                }
                try {
                    if (!App.settings.isConfigured) throw SpeakrException.NotConfigured()
                    SpeakrApi(App.settings.serverUrl, App.settings.apiToken).upload(File(path), tagIds)
                    App.queue.remove(path)
                    File(path).delete()
                    UiEvents.emit(UiEvent.Sent)
                } catch (e: Exception) {
                    // Failsafe: copy the recording to public Downloads and
                    // alert the user; the retry queue keeps trying anyway.
                    val savedName = App.saveRecordingToDownloads(path)
                    val retryMsg = if (savedName != null) {
                        App.context.getString(R.string.upload_failed_saved, savedName)
                    } else {
                        App.context.getString(R.string.upload_failed_retry)
                    }
                    UiEvents.emit(UiEvent.UploadFailed(retryMsg))
                    UploadWorker.kick()
                }
            } finally {
                App.sendArbiter.release(path)
                uploadingPath.value = null
                // Guarded: a send that finishes late must not clear the path of
                // a recording started (or paused) while it was in flight.
                App.recorder.clearSessionPath(path)
            }
        }
    }

    fun discard(path: String) {
        viewModelScope.launch(Dispatchers.IO) {
            File(path).delete()
            App.queue.remove(path)
            App.recorder.clearSessionPath(path)
        }
    }
}

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
            // Notifications are optional: a microphone foreground service works
            // without POST_NOTIFICATIONS, so only the mic gates recording.
            if (grants[Manifest.permission.RECORD_AUDIO] == true) {
                startRecordingService()
            } else if (!shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
                // Permanently denied: the snackbar offers a route to Settings.
                UiEvents.emit(UiEvent.MicPermissionBlocked)
            } else {
                UiEvents.emit(UiEvent.Toast(getString(R.string.permission_mic_required)))
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        SelfUpdate.registerStatusReceiver(this)
        setContent {
            val settings by App.settings.state.collectAsStateWithLifecycle()
            SpeakrTheme(themeMode = settings.themeMode) {
                // targetSdk 36 draws edge-to-edge by default. Fill the whole
                // window with the app background, then inset only the content
                // so controls stay clear of bars and cutouts — no letterboxing.
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                        Root(settings)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        UploadWorker.kick()
        vm.refreshTags()
        if (App.settings.autoUpdate && System.currentTimeMillis() - lastUpdateCheck >= UPDATE_CHECK_INTERVAL_MS) {
            lastUpdateCheck = System.currentTimeMillis()
            SelfUpdate.check()
        }
    }

    override fun onDestroy() {
        SelfUpdate.unregisterStatusReceiver(this)
        super.onDestroy()
    }

    private var lastUpdateCheck = 0L

    private fun startRecordingService() {
        ContextCompat.startForegroundService(
            this,
            Intent(this, RecorderService::class.java).setAction(RecorderService.ACTION_START),
        )
    }

    @Composable
    fun Root(settings: Settings) {
        val configured = settings.isConfigured
        var showSettings by rememberSaveable { mutableStateOf(!configured) }

        if (showSettings) {
            SetupScreen(
                vm = vm,
                onDone = { showSettings = false },
                onCancel = { if (configured) showSettings = false },
            )
        } else {
            RecordScreen(
                vm = vm,
                onOpenSettings = { showSettings = true },
                onStartRecording = { requestPermissionsAndRecord() },
            )
        }
    }

    private fun requestPermissionsAndRecord() {
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (needsPostNotification()) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(perms.toTypedArray())
    }
}

fun needsPostNotification(): Boolean = Build.VERSION.SDK_INT >= 33
