package dev.kalebjs.speakr.recorder.upload

import dev.kalebjs.speakr.recorder.data.PendingUpload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueTransitionTest {

    private fun entry(attempts: Int) = PendingUpload(
        path = "/recordings/a.m4a",
        tagIds = emptyList(),
        attempts = attempts,
    )

    @Test
    fun `failure increments attempts and records the time`() {
        val next = QueueTransition.afterFailure(entry(0), now = 1_000L)
        assertEquals(1, next.attempts)
        assertEquals(1_000L, next.lastAttemptAt)
        assertFalse(next.abandoned)
    }

    @Test
    fun `reaching the retry budget abandons the entry`() {
        val next = QueueTransition.afterFailure(entry(BackoffPolicy.MAX_ATTEMPTS - 1), now = 5_000L)
        assertEquals(BackoffPolicy.MAX_ATTEMPTS, next.attempts)
        assertTrue(next.abandoned)
    }

    @Test
    fun `attempts never exceed the retry budget`() {
        val next = QueueTransition.afterFailure(entry(BackoffPolicy.MAX_ATTEMPTS), now = 5_000L)
        assertEquals(BackoffPolicy.MAX_ATTEMPTS, next.attempts)
        assertTrue(next.abandoned)
    }

    @Test
    fun `below the budget the entry stays retryable`() {
        val next = QueueTransition.afterFailure(entry(BackoffPolicy.MAX_ATTEMPTS - 2), now = 5_000L)
        assertEquals(BackoffPolicy.MAX_ATTEMPTS - 1, next.attempts)
        assertFalse(next.abandoned)
    }

    @Test
    fun `the transition preserves the rest of the entry`() {
        val original = entry(1).copy(
            tagIds = listOf(3L, 4L),
            wifiOnly = true,
            holdForReview = true,
        )

        val next = QueueTransition.afterFailure(original, now = 9_000L)

        assertEquals(original.path, next.path)
        assertEquals(original.tagIds, next.tagIds)
        assertTrue(next.wifiOnly)
        assertTrue(next.holdForReview)
        assertEquals(9_000L, next.lastAttemptAt)
    }
}
