package dev.kalebjs.speakr.recorder.net

import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/**
 * One process-wide OkHttp client: a single dispatcher and connection pool for
 * every caller. Constructing a client per request (the old behavior) paid a
 * fresh TLS handshake on every retry and leaked a dispatcher per instance.
 * Callers that need different timeouts derive one with [OkHttpClient.newBuilder],
 * which reuses the same pool and dispatcher.
 */
object HttpClient {

    val shared: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .build()
    }
}
