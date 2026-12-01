package dev.kalebjs.speakr.recorder.upload

import org.junit.Assert.assertEquals
import org.junit.Test

class BackoffPolicyTest {

    @Test
    fun `no delay before the first attempt`() {
        assertEquals(0L, BackoffPolicy.delayFor(0))
        assertEquals(0L, BackoffPolicy.delayFor(-1))
    }

    @Test
    fun `backoff doubles from two minutes and caps at thirty`() {
        assertEquals(2L * 60_000L, BackoffPolicy.delayFor(1))
        assertEquals(4L * 60_000L, BackoffPolicy.delayFor(2))
        assertEquals(8L * 60_000L, BackoffPolicy.delayFor(3))
        assertEquals(16L * 60_000L, BackoffPolicy.delayFor(4))
        assertEquals(30L * 60_000L, BackoffPolicy.delayFor(5))
        assertEquals(30L * 60_000L, BackoffPolicy.delayFor(6))
        assertEquals(30L * 60_000L, BackoffPolicy.delayFor(10))
    }

    @Test
    fun `large attempt counts cannot overflow the delay`() {
        assertEquals(30L * 60_000L, BackoffPolicy.delayFor(Int.MAX_VALUE))
    }
}
