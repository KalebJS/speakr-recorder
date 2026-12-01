package dev.kalebjs.speakr.recorder.update

import dev.kalebjs.speakr.recorder.App
import dev.kalebjs.speakr.recorder.BuildConfig
import dev.kalebjs.speakr.recorder.net.HttpClient
import dev.kalebjs.speakr.recorder.ui.UiEvent
import dev.kalebjs.speakr.recorder.ui.UiEvents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Phases shown on the download overlay; DONE and FAILED end the flow. */
enum class UpdatePhase { DOWNLOADING, INSTALLING, DONE, FAILED }

/** Observable self-update UI state: banner, overlay, and unknown-source dialog. */
data class UpdateUiState(
    val info: UpdateInfo? = null,
    val phase: UpdatePhase = UpdatePhase.DONE,
    val progress: Int = 0,
    val needsUnknownSource: Boolean = false,
)

/**
 * GitHub Releases self-updater facade. Checking, downloading, and installing
 * run on coroutines; the UI observes [state] and install success arrives as a
 * one-shot [UiEvent.UpdateInstalled].
 */
object SelfUpdate {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val checker by lazy { UpdateChecker(HttpClient.shared) }
    private val installer by lazy { Installer(App.context, HttpClient.shared) }

    private val _state = MutableStateFlow(UpdateUiState())
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    /** Tag the user dismissed — not re-shown until the process restarts. */
    @Volatile
    private var dismissedTag: String? = null

    /** Fetch releases/latest in the background; result lands in [state]. */
    fun check() {
        scope.launch {
            val info = checker.latest(BuildConfig.VERSION_NAME, dismissedTag) ?: return@launch
            _state.update { it.copy(info = info) }
        }
    }

    /** User tapped the banner X — hide for this session. */
    fun dismiss() {
        dismissedTag = _state.value.info?.tag
        _state.update { it.copy(info = null) }
    }

    /** Clear the unknown-source explainer (dialog dismissed). */
    fun clearUnknownSourceFlag() {
        _state.update { it.copy(needsUnknownSource = false) }
    }

    fun downloadAndInstall() {
        val info = _state.value.info ?: return
        scope.launch {
            _state.update { it.copy(phase = UpdatePhase.DOWNLOADING, progress = 0) }
            val result = installer.downloadAndInstall(info) { progress ->
                _state.update { it.copy(progress = progress) }
            }
            when (result) {
                InstallResult.Started ->
                    _state.update { it.copy(phase = UpdatePhase.INSTALLING) }
                InstallResult.UnknownSource ->
                    _state.update {
                        it.copy(phase = UpdatePhase.DONE, needsUnknownSource = true)
                    }
                InstallResult.Failed ->
                    _state.update { it.copy(phase = UpdatePhase.DONE) }
            }
        }
    }

    /** Call from MainActivity.onCreate; the receiver reports install results. */
    fun registerStatusReceiver(activity: android.app.Activity) {
        installer.registerStatusReceiver(activity) { status ->
            when (status) {
                InstallStatus.Success -> {
                    _state.update { it.copy(phase = UpdatePhase.DONE, info = null) }
                    UiEvents.emit(UiEvent.UpdateInstalled)
                }
                InstallStatus.Finished ->
                    _state.update { it.copy(phase = UpdatePhase.DONE) }
            }
        }
    }

    fun unregisterStatusReceiver(activity: android.app.Activity) {
        installer.unregisterStatusReceiver(activity)
    }
}
