package dev.kalebjs.speakr.recorder.net

import java.io.IOException

/**
 * Typed API failures. The upload worker used to decide "stop hammering" by
 * substring-matching exception messages ("Server error 5", "timeout", ...),
 * which is brittle and locale-dependent. Callers switch on the type instead.
 */
sealed class SpeakrException(message: String, cause: Throwable? = null) :
    IOException(message, cause) {

    /** 401 — the token is wrong or expired. Retrying cannot help. */
    class Unauthorized : SpeakrException("Invalid or expired token")

    /** Non-2xx response. [body] is a short excerpt for diagnostics. */
    class Http(val code: Int, val body: String?) : SpeakrException("Server error $code")

    /** Transport failure: DNS, connect, TLS, timeout, socket. */
    class Network(cause: Throwable) : SpeakrException("Network error", cause)

    /** No server URL or token configured yet. */
    class NotConfigured : SpeakrException("Not configured")

    /** A 2xx response with a body that does not match the API contract. */
    class Malformed : SpeakrException("Unexpected server response")
}

/** Server-side or transport failures: stop the drain and retry on the next kick. */
val SpeakrException.isUnrecoverable: Boolean
    get() = when (this) {
        is SpeakrException.Unauthorized -> true
        is SpeakrException.Http -> code >= 500
        is SpeakrException.Network -> true
        is SpeakrException.NotConfigured -> true
        is SpeakrException.Malformed -> true
    }
