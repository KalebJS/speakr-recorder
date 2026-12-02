package dev.kalebjs.speakr.recorder.ai

import dev.kalebjs.speakr.recorder.data.Settings

/** Everything needed to make one provider call. Never logged. */
data class AiConfig(
    val provider: AiProvider,
    val apiKey: String,
    val model: String,
    /** Normalized base URL that already includes the API version segment. */
    val baseUrl: String,
) {
    val chatUrl: String
        get() = when (provider.dialect) {
            AiDialect.OPENAI -> "$baseUrl/chat/completions"
            AiDialect.ANTHROPIC -> "$baseUrl/messages"
        }

    val modelsUrl: String get() = "$baseUrl/models"

    companion object {
        fun from(provider: AiProvider, apiKey: String, model: String, baseUrlOverride: String): AiConfig = AiConfig(
            provider = provider,
            apiKey = apiKey.trim(),
            model = model.trim(),
            baseUrl = provider.resolveBaseUrl(baseUrlOverride),
        )
    }
}

/** Null unless the user has enabled and completed the AI setup. */
fun Settings.aiConfig(): AiConfig? {
    val provider = aiProvider
    return if (provider != null && aiConfigured) {
        AiConfig.from(provider, aiApiKey, aiModel, aiBaseUrlOverride)
    } else {
        null
    }
}
