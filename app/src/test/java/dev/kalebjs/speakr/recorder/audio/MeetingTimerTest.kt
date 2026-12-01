package dev.kalebjs.speakr.recorder.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeetingTimerTest {

    @Test
    fun `idle timer has no remaining time`() {
        val timer = MeetingTimer()

        assertNull(timer.remainingSeconds(1_000))
        assertFalse(timer.hasExpired(1_000))
        assertNull(timer.totalSeconds)
    }

    @Test
    fun `remaining rounds up and reaches zero at the deadline`() {
        val timer = MeetingTimer()
        timer.start(durationSeconds = 1_800, nowElapsedMillis = 10_000)

        assertEquals(1_800L, timer.remainingSeconds(10_000))
        assertEquals(1_740L, timer.remainingSeconds(70_000))
        assertEquals(1L, timer.remainingSeconds(10_000 + 1_799_001))
        assertEquals(0L, timer.remainingSeconds(10_000 + 1_800_000))
        assertEquals(0L, timer.remainingSeconds(10_000 + 1_900_000))
        assertEquals(1_800L, timer.totalSeconds)
    }

    @Test
    fun `expiry is exclusive to the deadline`() {
        val timer = MeetingTimer()
        timer.start(durationSeconds = 60, nowElapsedMillis = 5_000)

        assertFalse(timer.hasExpired(5_000 + 59_999))
        assertTrue(timer.hasExpired(5_000 + 60_000))
        assertTrue(timer.hasExpired(5_000 + 60_001))
    }

    @Test
    fun `starting again replaces the previous deadline`() {
        val timer = MeetingTimer()
        timer.start(durationSeconds = 300, nowElapsedMillis = 0)
        timer.start(durationSeconds = 600, nowElapsedMillis = 100_000)

        assertEquals(600L, timer.totalSeconds)
        assertEquals(600L, timer.remainingSeconds(100_000))
        assertFalse(timer.hasExpired(400_000))
        assertTrue(timer.hasExpired(700_000))
    }

    @Test
    fun `clear disarms the timer`() {
        val timer = MeetingTimer()
        timer.start(durationSeconds = 60, nowElapsedMillis = 0)

        timer.clear()

        assertNull(timer.totalSeconds)
        assertNull(timer.remainingSeconds(0))
        assertFalse(timer.hasExpired(1_000))
    }

    @Test
    fun `negative durations clamp to zero`() {
        val timer = MeetingTimer()
        timer.start(durationSeconds = -5, nowElapsedMillis = 0)

        assertEquals(0L, timer.totalSeconds)
        assertEquals(0L, timer.remainingSeconds(0))
        assertTrue(timer.hasExpired(0))
    }
}
