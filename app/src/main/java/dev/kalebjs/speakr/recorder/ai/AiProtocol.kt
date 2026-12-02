package dev.kalebjs.speakr.recorder.ai

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.util.Locale

/**
 * Wire formats for the two provider dialects. Keeping these top-level and free
 * of OkHttp makes the request/response contract straightforward to test.
 */
private val protocolJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

internal fun openAiPayload(model: String, prompt: String): JsonObject = buildJsonObject {
    put("model", model)
    // Ollama's OpenAI-compatible endpoint defaults to SSE; the others are
    // explicitly told not to stream so one response body contains it all.
    put("stream", false)
    putJsonArray("messages") {
        add(systemMessage())
        add(userMessage(prompt))
    }
}

internal fun anthropicPayload(model: String, prompt: String, maxTokens: Int): JsonObject = buildJsonObject {
    put("model", model)
    put("max_tokens", maxTokens)
    put("system", SUMMARY_SYSTEM_PROMPT)
    putJsonArray("messages") { add(userMessage(prompt)) }
}

private fun systemMessage(): JsonObject = buildJsonObject {
    put("role", "system")
    put("content", SUMMARY_SYSTEM_PROMPT)
}

private fun userMessage(prompt: String): JsonObject = buildJsonObject {
    put("role", "user")
    put("content", prompt)
}

internal fun openAiText(raw: String): String {
    val dto = runCatching { protocolJson.decodeFromString<OpenAiChatDto>(raw) }.getOrNull()
        ?: throw AiException.Malformed()
    val content = dto.choices.firstOrNull()?.message?.content
    if (!content.isNullOrBlank()) return content
    // Some gateways return a 200 with an error object instead of choices.
    throw AiException.Malformed(providerError(raw))
}

internal fun anthropicText(raw: String): String {
    val dto = runCatching { protocolJson.decodeFromString<AnthropicResponseDto>(raw) }.getOrNull()
        ?: throw AiException.Malformed()
    val text = dto.content
        .filter { it.type == null || it.type == "text" }
        .mapNotNull { it.text }
        .joinToString("\n")
        .trim()
    if (text.isNotEmpty()) return text
    throw AiException.Malformed(providerError(raw))
}

private fun providerError(raw: String): String? {
    val obj = runCatching { protocolJson.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return null
    return when (val error = obj["error"]) {
        null -> null
        is JsonPrimitive -> error.content.takeIf { it.isNotBlank() }
        is JsonObject -> (error["message"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
        else -> null
    }
}

internal fun parseModels(raw: String, provider: AiProvider): List<AiModel> {
    val dto = runCatching { protocolJson.decodeFromString<ModelListDto>(raw) }.getOrNull()
        ?: throw AiException.Malformed()
    return (dto.data + dto.models)
        .mapNotNull { it.toModel() }
        .filter { provider == AiProvider.ANTHROPIC || looksLikeChatModel(it.id) }
        .distinctBy { it.id }
        .sortedBy { it.label.lowercase(Locale.US) }
}

private fun ModelEntry.toModel(): AiModel? {
    val apiId = (id ?: modelId ?: model ?: name)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val label = (displayName ?: name)?.trim()?.takeIf { it.isNotEmpty() } ?: apiId
    return AiModel(id = apiId, label = label)
}

/**
 * OpenAI, Grok, and OpenRouter catalogs mix chat models with embeddings,
 * speech, and image tools. The app only needs text generation; manual entry
 * still allows anything the filter hides.
 */
private fun looksLikeChatModel(id: String): Boolean =
    NON_CHAT_MARKERS.none { marker -> id.contains(marker, ignoreCase = true) }

private val NON_CHAT_MARKERS = listOf(
    "embed",
    "whisper",
    "tts",
    "dall-e",
    "moderation",
    "transcribe",
    "image",
    "audio",
    "realtime",
    "davinci",
    "babbage",
    "rerank",
    "sora",
    "video",
)

@Serializable
private data class OpenAiChatDto(val choices: List<OpenAiChoice> = emptyList())

@Serializable
private data class OpenAiChoice(val message: OpenAiMessage? = null)

@Serializable
private data class OpenAiMessage(val content: String? = null)

@Serializable
private data class AnthropicResponseDto(val content: List<AnthropicBlock> = emptyList())

@Serializable
private data class AnthropicBlock(val type: String? = null, val text: String? = null)

@Serializable
private data class ModelListDto(val data: List<ModelEntry> = emptyList(), val models: List<ModelEntry> = emptyList())

@Serializable
private data class ModelEntry(
    val id: String? = null,
    @SerialName("model_id") val modelId: String? = null,
    val name: String? = null,
    val model: String? = null,
    @SerialName("display_name") val displayName: String? = null,
)
