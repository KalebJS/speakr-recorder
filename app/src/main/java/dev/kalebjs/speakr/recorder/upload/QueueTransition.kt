package dev.kalebjs.speakr.recorder.upload

import dev.kalebjs.speakr.recorder.data.PendingUpload

/** Pure queue state transitions, kept separate from persistence for testing. */
object QueueTransition {

    /**
     * Record one failed upload attempt. Reaching the retry budget marks the
     * entry abandoned so the worker stops retrying, re-alerting, and copying
     * the file to Downloads on every pass.
     */
    fun afterFailure(item: PendingUpload, now: Long): PendingUpload {
        val attempts = (item.attempts + 1).coerceAtMost(BackoffPolicy.MAX_ATTEMPTS)
        return item.copy(
            attempts = attempts,
            lastAttemptAt = now,
            abandoned = attempts >= BackoffPolicy.MAX_ATTEMPTS,
        )
    }
}
