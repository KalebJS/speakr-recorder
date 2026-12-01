package dev.kalebjs.speakr.recorder.upload

import dev.kalebjs.speakr.recorder.data.PendingUpload
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueuePolicyTest {

    private val now = 10_000_000L

    private fun entry(
        attempts: Int = 0,
        lastAttemptAt: Long = now,
        wifiOnly: Boolean = false,
        holdForReview: Boolean = false,
        abandoned: Boolean = false,
    ) = PendingUpload(
        path = "/r/a.m4a",
        tagIds = emptyList(),
        attempts = attempts,
        lastAttemptAt = lastAttemptAt,
        wifiOnly = wifiOnly,
        holdForReview = holdForReview,
        abandoned = abandoned,
    )

    @Test
    fun `fresh entries are attempted`() {
        assertTrue(QueuePolicy.canAttempt(entry(), now, metered = true))
    }

    @Test
    fun `abandoned entries are never attempted`() {
        assertFalse(
            QueuePolicy.canAttempt(
                entry(attempts = BackoffPolicy.MAX_ATTEMPTS, abandoned = true),
                now,
                metered = false,
            ),
        )
    }

    @Test
    fun `entries inside the backoff window wait`() {
        val delay = BackoffPolicy.delayFor(2)
        assertFalse(
            QueuePolicy.canAttempt(
                entry(attempts = 2, lastAttemptAt = now - delay + 1),
                now,
                metered = false,
            ),
        )
    }

    @Test
    fun `entries at the backoff boundary retry`() {
        val delay = BackoffPolicy.delayFor(2)
        assertTrue(
            QueuePolicy.canAttempt(
                entry(attempts = 2, lastAttemptAt = now - delay),
                now,
                metered = false,
            ),
        )
    }

    @Test
    fun `wifiOnly entries wait on a metered network`() {
        assertFalse(QueuePolicy.canAttempt(entry(wifiOnly = true), now, metered = true))
    }

    @Test
    fun `wifiOnly entries run on an unmetered network`() {
        assertTrue(QueuePolicy.canAttempt(entry(wifiOnly = true), now, metered = false))
    }

    @Test
    fun `review-only entries wait for an explicit send`() {
        assertFalse(QueuePolicy.canAttempt(entry(holdForReview = true), now, metered = false))
    }

    @Test
    fun `a failed explicit send re-enters the retry path`() {
        val delay = BackoffPolicy.delayFor(1)
        assertTrue(
            QueuePolicy.canAttempt(
                entry(attempts = 1, lastAttemptAt = now - delay, holdForReview = true),
                now,
                metered = false,
            ),
        )
    }

    @Test
    fun `abandoned wins over every other condition`() {
        assertFalse(
            QueuePolicy.canAttempt(
                entry(attempts = 10, wifiOnly = true, holdForReview = true, abandoned = true),
                now,
                metered = false,
            ),
        )
    }

    @Test
    fun `the first attempt ignores the initial timestamp`() {
        assertTrue(
            QueuePolicy.canAttempt(
                entry(attempts = 0, lastAttemptAt = now + 60_000),
                now,
                metered = true,
            ),
        )
    }
}
