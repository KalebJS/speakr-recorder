package dev.kalebjs.speakr.recorder.ai

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Model catalog and connection-test state for the setup screen. Kept out of the
 * activity's [dev.kalebjs.speakr.recorder.MainViewModel] so that class stays
 * focused on recording and uploads.
 */
class AiSetupController(private val scope: CoroutineScope, private val client: AiClient = AiClient()) {
    var models by mutableStateOf<List<AiModel>>(emptyList())
        private set
    var modelsProvider by mutableStateOf<AiProvider?>(null)
        private set
    var modelsLoading by mutableStateOf(false)
        private set
    var modelsLoaded by mutableStateOf(false)
        private set
    var modelsFailure by mutableStateOf<AiFailure?>(null)
        private set
    var testing by mutableStateOf(false)
        private set
    var testOk by mutableStateOf(false)
        private set
    var testFailure by mutableStateOf<AiFailure?>(null)
        private set

    private var modelsGeneration = 0
    private var testGeneration = 0

    /** Fetch the provider's live model list; a manual id remains possible. */
    fun loadModels(provider: AiProvider, apiKey: String, baseUrl: String) {
        if (modelsLoading) return
        modelsLoading = true
        modelsLoaded = false
        modelsFailure = null
        val generation = ++modelsGeneration
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    client.listModels(AiConfig.from(provider, apiKey, "", baseUrl))
                }
            }
            // A provider switch resets the catalog; discard the old answer.
            if (generation != modelsGeneration) return@launch
            result.fold(
                onSuccess = { list ->
                    models = list
                    modelsProvider = provider
                    modelsLoaded = true
                    modelsLoading = false
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    modelsFailure = error.toAiFailure()
                    modelsLoading = false
                },
            )
        }
    }

    /**
     * Send a fixed two-line transcript to prove the endpoint, key, and model
     * work together before the user relies on the AI tab mid-meeting.
     */
    fun testConnection(provider: AiProvider, apiKey: String, model: String, baseUrl: String) {
        if (testing) return
        testing = true
        testOk = false
        testFailure = null
        val generation = ++testGeneration
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    client.summarize(AiConfig.from(provider, apiKey, model, baseUrl), TEST_TRANSCRIPT, 0)
                }
            }
            if (generation != testGeneration) return@launch
            result.fold(
                onSuccess = {
                    testOk = true
                    testing = false
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    testFailure = error.toAiFailure()
                    testing = false
                },
            )
        }
    }

    /** A field changed after a test, so the old result no longer applies. */
    fun resetTest() {
        testGeneration++
        testing = false
        testOk = false
        testFailure = null
    }

    /** A provider switch invalidates the previous catalog and any load. */
    fun resetModels() {
        modelsGeneration++
        models = emptyList()
        modelsProvider = null
        modelsLoading = false
        modelsLoaded = false
        modelsFailure = null
    }
}

/** Two lines are enough to validate the endpoint, key, and model together. */
private const val TEST_TRANSCRIPT = "Alice: We should ship the release on Friday.\nBob: I'll update the changelog."
