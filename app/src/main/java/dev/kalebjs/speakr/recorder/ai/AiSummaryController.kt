package dev.kalebjs.speakr.recorder.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class AiSummaryPhase { IDLE, LOADING, READY, ERROR }

/**
 * State for the AI tab of one recording session. [sessionPath] keys the state
 * to the recording it belongs to, so a new session can never render the
 * previous meeting's summary while its first request is in flight.
 */
data class AiSummaryState(
    val sessionPath: String? = null,
    val phase: AiSummaryPhase = AiSummaryPhase.IDLE,
    val summary: MeetingSummary? = null,
    val updatedAtMillis: Long? = null,
    val failure: AiFailure? = null,
)

/**
 * Drives the AI tab. The first visit to the tab summarizes once
 * ([autoSummarize]); after that only an explicit [refresh] sends the transcript
 * again. A failed auto-run stays failed until the user asks for a retry, so a
 * bad key cannot hammer a provider every time the tab opens.
 */
class AiSummaryController(
    private val scope: CoroutineScope,
    private val config: () -> AiConfig?,
    private val summarizer: AiSummarizer = AiClient(),
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow(AiSummaryState())
    val state: StateFlow<AiSummaryState> = _state.asStateFlow()

    /**
     * Incremented for every accepted request. A late response from an older
     * request (or an older session) is dropped instead of overwriting newer
     * state. Blocking OkHttp calls cannot be cancelled mid-flight, so this is
     * the guard that matters.
     */
    private var generation = 0

    fun autoSummarize(sessionPath: String, transcript: String, elapsedSeconds: Long) {
        val current = _state.value
        // A config change mid-recording must not turn a first-visit auto-run
        // into a visible error; the tab is hidden when AI is off.
        val shouldStart = canStart(sessionPath, transcript) &&
            config() != null &&
            !(current.sessionPath == sessionPath && current.phase != AiSummaryPhase.IDLE)
        if (shouldStart) start(sessionPath, transcript, elapsedSeconds)
    }

    fun refresh(sessionPath: String, transcript: String, elapsedSeconds: Long) {
        if (!canStart(sessionPath, transcript)) return
        val current = _state.value
        if (current.sessionPath == sessionPath && current.phase == AiSummaryPhase.LOADING) return
        start(sessionPath, transcript, elapsedSeconds)
    }

    private fun canStart(sessionPath: String, transcript: String): Boolean =
        sessionPath.isNotBlank() && transcript.isNotBlank()

    /**
     * The boundary between provider failures and the UI: every failure becomes
     * state instead of escaping into the transcript screen.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun start(sessionPath: String, transcript: String, elapsedSeconds: Long) {
        val activeConfig = config()
        if (activeConfig == null) {
            _state.value = AiSummaryState(
                sessionPath = sessionPath,
                phase = AiSummaryPhase.ERROR,
                failure = AiFailure(AiFailureKind.NOT_CONFIGURED),
            )
            return
        }

        val requestGeneration = ++generation
        val previous = _state.value.takeIf { it.sessionPath == sessionPath }
        _state.value = AiSummaryState(
            sessionPath = sessionPath,
            phase = AiSummaryPhase.LOADING,
            summary = previous?.summary,
            updatedAtMillis = previous?.updatedAtMillis,
        )

        scope.launch {
            val result = try {
                Result.success(summarizer.summarize(activeConfig, transcript, elapsedSeconds))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            if (requestGeneration != generation) return@launch
            _state.value = result.fold(
                onSuccess = { summary ->
                    AiSummaryState(
                        sessionPath = sessionPath,
                        phase = AiSummaryPhase.READY,
                        summary = summary,
                        updatedAtMillis = now(),
                    )
                },
                onFailure = { error ->
                    AiSummaryState(
                        sessionPath = sessionPath,
                        phase = AiSummaryPhase.ERROR,
                        summary = previous?.summary,
                        updatedAtMillis = previous?.updatedAtMillis,
                        failure = error.toAiFailure(),
                    )
                },
            )
        }
    }
}
