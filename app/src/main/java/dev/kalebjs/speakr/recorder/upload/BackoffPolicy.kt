package dev.kalebjs.speakr.recorder.upload

/** Retry policy for the upload queue. */
object BackoffPolicy {

    /** Failed attempts before an entry is abandoned and left for the user. */
    const val MAX_ATTEMPTS = 10

    private const val BASE_DELAY_MS = 2L * 60_000L
    private const val MAX_DELAY_MS = 30L * 60_000L

    /** Delay before retrying an entry that has already failed [attempts] times. */
    fun delayFor(attempts: Int): Long {
        if (attempts <= 0) return 0L
        val exponent = (attempts - 1).coerceIn(0, 4)
        return minOf(BASE_DELAY_MS shl exponent, MAX_DELAY_MS)
    }
}
