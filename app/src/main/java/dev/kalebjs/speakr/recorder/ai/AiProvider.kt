package dev.kalebjs.speakr.recorder.ai

/**
 * AI backends the recorder can talk to directly from the phone. Four of them
 * speak the OpenAI chat-completions dialect; Anthropic has its own wire format.
 *
 * Model names are never hardcoded: they change too often. The setup screen
 * loads the live catalog from [defaultBaseUrl] and accepts a manual id.
 */
enum class AiProvider(
    val displayName: String,
    val defaultBaseUrl: String,
    val dialect: AiDialect,
    val requiresKey: Boolean = true,
) {
    OPENAI("OpenAI", "https://api.openai.com/v1", AiDialect.OPENAI),
    ANTHROPIC("Anthropic", "https://api.anthropic.com/v1", AiDialect.ANTHROPIC),
    GROK("Grok (xAI)", "https://api.x.ai/v1", AiDialect.OPENAI),
    OPENROUTER("OpenRouter", "https://openrouter.ai/api/v1", AiDialect.OPENAI),
    OLLAMA("Ollama", "http://localhost:11434/v1", AiDialect.OPENAI, requiresKey = false),
    ;

    companion object {
        fun fromStored(value: String?): AiProvider? = entries.firstOrNull { it.name == value }
    }
}

enum class AiDialect { OPENAI, ANTHROPIC }

/**
 * Normalize what the user typed into a base URL. A missing scheme is assumed
 * to be `http://` — that is what a LAN Ollama address looks like in practice.
 */
fun normalizeBaseUrl(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
        trimmed
    } else {
        "http://$trimmed"
    }
    val withoutTrailingSlash = withScheme.trimEnd('/')
    // Reject a scheme with no host instead of producing "http:".
    return if (withoutTrailingSlash == "http:" || withoutTrailingSlash == "https:") "" else withoutTrailingSlash
}

/**
 * Resolve the stored override (or the provider default) to the versioned base
 * every endpoint hangs off. Ollama users normally enter `http://host:11434`,
 * so the `/v1` that its OpenAI-compatible API needs is appended here.
 */
fun AiProvider.resolveBaseUrl(override: String): String {
    var base = normalizeBaseUrl(override.ifBlank { defaultBaseUrl })
    if (this == AiProvider.OLLAMA && base.isNotEmpty() && !base.endsWith("/v1")) {
        base = "$base/v1"
    }
    return base
}

/** True when saving these values should enable the AI tab. */
fun AiProvider.isSetupComplete(apiKey: String, model: String, baseUrlOverride: String): Boolean {
    val base = resolveBaseUrl(baseUrlOverride)
    val authority = when {
        base.startsWith("http://") -> base.removePrefix("http://")
        base.startsWith("https://") -> base.removePrefix("https://")
        else -> ""
    }
    val keyOk = !requiresKey || apiKey.isNotBlank()
    return model.isNotBlank() && keyOk && authority.substringBefore('/').isNotBlank()
}
