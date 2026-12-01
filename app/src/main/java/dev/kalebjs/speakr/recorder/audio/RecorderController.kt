package dev.kalebjs.speakr.recorder.audio

import dev.kalebjs.speakr.recorder.data.SessionPath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Process-scoped recording state shared by the service, the transcription
 * sink, and the UI. Replaces the old `App` LiveData bus.
 *
 * [SessionPath] remains the authoritative send target: upload bookkeeping runs
 * on background threads, and a late send of file A must not clear the path of
 * file B. [RecordingState.pendingPath] is only the observable mirror.
 */
class RecorderController {

    private val sessionPath = SessionPath()
    private val _state = MutableStateFlow(RecordingState())
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    fun currentSessionPath(): String? = sessionPath.value

    /** Point the session at [path], or null once it has been consumed. */
    fun setSessionPath(path: String?) {
        sessionPath.set(path)
        _state.update { it.copy(pendingPath = path) }
    }

    /**
     * Clear the send target — but only if it still points at [path]. Pass null
     * to force-clear when the owning session is aborting or finalizing.
     */
    fun clearSessionPath(path: String? = null): Boolean {
        if (!sessionPath.clear(path)) return false
        _state.update { it.copy(pendingPath = null) }
        return true
    }

    /** A capture session started; reset every per-session field at once. */
    fun onStarted(path: String) {
        sessionPath.set(path)
        _state.value = RecordingState(recording = true, pendingPath = path)
    }

    fun onPaused(paused: Boolean) {
        _state.update { it.copy(paused = paused) }
    }

    fun onTick(seconds: Long) {
        _state.update { it.copy(elapsedSeconds = seconds) }
    }

    fun onLevel(rms: Double) {
        _state.update { it.copy(level = rms) }
    }

    fun onTranscription(text: String) {
        _state.update { it.copy(transcript = text) }
    }

    /** Arm (or replace) the meeting timer for the current session. */
    fun onTimerSet(totalSeconds: Long, remainingSeconds: Long) {
        _state.update {
            it.copy(
                timerTotalSeconds = totalSeconds,
                timerRemainingSeconds = remainingSeconds,
            )
        }
    }

    fun onTimerTick(remainingSeconds: Long) {
        _state.update { it.copy(timerRemainingSeconds = remainingSeconds) }
    }

    fun onTimerCleared() {
        _state.update {
            it.copy(
                timerTotalSeconds = null,
                timerRemainingSeconds = null,
            )
        }
    }

    /** Capture ended; the send target (if any) stays for review. */
    fun onFinished() {
        _state.update {
            it.copy(
                recording = false,
                paused = false,
                timerTotalSeconds = null,
                timerRemainingSeconds = null,
            )
        }
    }

    /** Clear the clock and waveform once the recording was sent or discarded. */
    fun resetClockAndLevel() {
        _state.update { it.copy(elapsedSeconds = 0, level = 0.0) }
    }
}
