package dev.kalebjs.speakr.recorder.audio

/**
 * Wall-clock countdown for the meeting timer. Pure logic so the service can
 * drive it from the capture loop (no alarms, screen-off safe) and tests can
 * fake time. A null deadline means no timer is armed.
 */
internal class MeetingTimer {

    @Volatile private var deadlineElapsedMillis: Long? = null

    @Volatile private var total: Long? = null

    /** Total duration of the armed timer, or null when idle. */
    val totalSeconds: Long?
        get() = total

    /** Arm a timer of [durationSeconds] starting at [nowElapsedMillis]. */
    fun start(durationSeconds: Long, nowElapsedMillis: Long) {
        val safeDuration = durationSeconds.coerceAtLeast(0)
        total = safeDuration
        deadlineElapsedMillis = nowElapsedMillis + safeDuration * MILLIS_PER_SECOND
    }

    /** Whole seconds left (rounded up), 0 at/after the deadline, null when idle. */
    fun remainingSeconds(nowElapsedMillis: Long): Long? {
        val deadline = deadlineElapsedMillis ?: return null
        val remainingMillis = deadline - nowElapsedMillis
        return if (remainingMillis <= 0) {
            0
        } else {
            (remainingMillis + ROUND_UP_MILLIS) / MILLIS_PER_SECOND
        }
    }

    fun hasExpired(nowElapsedMillis: Long): Boolean {
        val deadline = deadlineElapsedMillis ?: return false
        return nowElapsedMillis >= deadline
    }

    fun clear() {
        deadlineElapsedMillis = null
        total = null
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1_000L
        const val ROUND_UP_MILLIS = MILLIS_PER_SECOND - 1
    }
}
