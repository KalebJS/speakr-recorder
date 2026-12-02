package dev.kalebjs.speakr.recorder.ai

import java.io.IOException

/**
 * Typed provider failures. The UI maps [AiFailureKind] to a string resource so
 * error text stays localized and no provider body or key is shown raw.
 */
sealed class AiException(message: String, cause: Throwable? = null) : IOException(message, cause) {

    /** No provider, key, or model configured. */
    class NotConfigured : AiException("AI is not configured")

    /** 401 — the key was rejected; retrying cannot help. */
    class Unauthorized : AiException("API key rejected")

    /** 429 — back off before asking again. */
    class RateLimited : AiException("Provider rate limit")

    /** Any other non-2xx response; [body] is a short diagnostic excerpt. */
    class Http(val code: Int, val body: String?) : AiException("Provider error $code")

    /** Transport failure: DNS, connect, TLS, timeout. */
    class Network(cause: Throwable) : AiException("Network error", cause)

    /** A 2xx response whose body does not match the provider contract. */
    class Malformed(val detail: String? = null, cause: Throwable? = null) :
        AiException("Unexpected provider response", cause)

    /** Nothing has been transcribed yet. */
    class NoTranscript : AiException("Transcript is empty")
}

enum class AiFailureKind {
    NOT_CONFIGURED,
    UNAUTHORIZED,
    RATE_LIMITED,
    HTTP,
    NETWORK,
    MALFORMED,
    EMPTY_TRANSCRIPT,
    UNKNOWN,
}

/** Localizable failure state kept in the summary controller and settings model. */
data class AiFailure(val kind: AiFailureKind, val code: Int? = null, val detail: String? = null)

fun AiException.toFailure(): AiFailure = when (this) {
    is AiException.NotConfigured -> AiFailure(AiFailureKind.NOT_CONFIGURED)
    is AiException.Unauthorized -> AiFailure(AiFailureKind.UNAUTHORIZED)
    is AiException.RateLimited -> AiFailure(AiFailureKind.RATE_LIMITED)
    is AiException.Http -> AiFailure(AiFailureKind.HTTP, code = code, detail = body?.take(MAX_DETAIL_CHARS))
    is AiException.Network -> AiFailure(AiFailureKind.NETWORK)
    is AiException.Malformed -> AiFailure(AiFailureKind.MALFORMED, detail = detail?.take(MAX_DETAIL_CHARS))
    is AiException.NoTranscript -> AiFailure(AiFailureKind.EMPTY_TRANSCRIPT)
}

fun Throwable.toAiFailure(): AiFailure = when (this) {
    is AiException -> toFailure()
    else -> AiFailure(AiFailureKind.UNKNOWN, detail = message?.take(MAX_DETAIL_CHARS))
}

private const val MAX_DETAIL_CHARS = 240
