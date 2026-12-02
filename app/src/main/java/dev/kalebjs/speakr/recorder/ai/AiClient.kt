package dev.kalebjs.speakr.recorder.ai

import dev.kalebjs.speakr.recorder.net.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/** One selectable model id, with a nicer label when the provider supplies one. */
data class AiModel(val id: String, val label: String = id)

/** Seam for tests; [AiClient] is the production implementation. */
fun interface AiSummarizer {
    @Throws(AiException::class)
    suspend fun summarize(config: AiConfig, transcript: String, elapsedSeconds: Long): MeetingSummary
}

/**
 * Direct client for the five supported providers. OpenAI, Grok, OpenRouter, and
 * Ollama all speak the OpenAI chat-completions dialect, so they share a request
 * path; Anthropic gets its native messages format. Everything runs from the
 * phone — there is no proxy and no server-side key.
 *
 * The client maps every failure to [AiException] so the UI never has to inspect
 * provider prose. Keys are only ever placed in auth headers, never in errors.
 */
class AiClient(private val client: OkHttpClient = generationClient()) : AiSummarizer {
    @Throws(AiException::class)
    override suspend fun summarize(config: AiConfig, transcript: String, elapsedSeconds: Long): MeetingSummary =
        withContext(Dispatchers.IO) {
            if (transcript.isBlank()) throw AiException.NoTranscript()
            val prompt = buildSummaryPrompt(transcript, elapsedSeconds)
            val payload = when (config.provider.dialect) {
                AiDialect.OPENAI -> openAiPayload(config.model, prompt)
                AiDialect.ANTHROPIC -> anthropicPayload(config.model, prompt, ANTHROPIC_MAX_TOKENS)
            }
            val text = execute(chatRequest(config, payload)) { response ->
                val body = response.body?.string().orEmpty()
                when (config.provider.dialect) {
                    AiDialect.OPENAI -> openAiText(body)
                    AiDialect.ANTHROPIC -> anthropicText(body)
                }
            }
            parseSummaryResponse(text).also {
                if (!it.hasContent) throw AiException.Malformed()
            }
        }

    @Throws(AiException::class)
    suspend fun listModels(config: AiConfig): List<AiModel> = withContext(Dispatchers.IO) {
        execute(modelsRequest(config)) { response ->
            parseModels(response.body?.string().orEmpty(), config.provider)
        }
    }

    private fun chatRequest(config: AiConfig, payload: JsonObject): Request = authedRequest(config, config.chatUrl)
        .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
        .build()

    private fun modelsRequest(config: AiConfig): Request = authedRequest(config, config.modelsUrl).build()

    private fun authedRequest(config: AiConfig, url: String): Request.Builder {
        val builder = Request.Builder().url(url).header("Accept", "application/json")
        when (config.provider.dialect) {
            AiDialect.OPENAI -> if (config.apiKey.isNotBlank()) {
                builder.header("Authorization", "Bearer ${config.apiKey}")
            }

            AiDialect.ANTHROPIC -> {
                builder.header("x-api-key", config.apiKey)
                builder.header("anthropic-version", ANTHROPIC_VERSION)
            }
        }
        return builder
    }

    /**
     * Boundary that guarantees callers only see [AiException]. Provider bodies
     * and hand-written JSON can fail in ways the parsing helpers do not
     * enumerate, so the catch-all is intentional; its message is kept for the
     * diagnostic detail shown under the friendly error.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun <T> execute(request: Request, read: (Response) -> T): T = try {
        client.newCall(request).execute().use { response ->
            if (response.code == HTTP_UNAUTHORIZED) throw AiException.Unauthorized()
            if (response.code == HTTP_TOO_MANY_REQUESTS) throw AiException.RateLimited()
            if (!response.isSuccessful) {
                throw AiException.Http(response.code, response.body?.string()?.take(MAX_ERROR_BODY_CHARS))
            }
            read(response)
        }
    } catch (e: AiException) {
        throw e
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        throw AiException.Network(e)
    } catch (e: Exception) {
        throw AiException.Malformed(e.message?.take(MAX_ERROR_BODY_CHARS), e)
    }

    private companion object {
        const val ANTHROPIC_VERSION = "2026-10-21"
        const val ANTHROPIC_MAX_TOKENS = 1_200
        const val MAX_ERROR_BODY_CHARS = 300
        const val HTTP_UNAUTHORIZED = 401
        const val HTTP_TOO_MANY_REQUESTS = 429
        const val READ_TIMEOUT_SECONDS = 120L
        const val CALL_TIMEOUT_SECONDS = 180L
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        /**
         * Summaries can take a minute on a local model or a reasoning model.
         * Derive from the shared client so the connection pool and dispatcher
         * are reused; only the timeouts differ.
         */
        fun generationClient(): OkHttpClient = HttpClient.shared.newBuilder()
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }
}
