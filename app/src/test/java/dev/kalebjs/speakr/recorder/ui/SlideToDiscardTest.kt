package dev.kalebjs.speakr.recorder.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SlideToDiscardTest {

    @Test
    fun `released before the commit threshold springs back`() {
        assertFalse(shouldDiscard(offsetPx = 79f, maxOffsetPx = 100f))
    }

    @Test
    fun `released at the commit threshold discards`() {
        assertTrue(shouldDiscard(offsetPx = 80f, maxOffsetPx = 100f))
    }

    @Test
    fun `full travel discards`() {
        assertTrue(shouldDiscard(offsetPx = 100f, maxOffsetPx = 100f))
    }

    @Test
    fun `unmeasured track cannot discard`() {
        assertFalse(shouldDiscard(offsetPx = 0f, maxOffsetPx = 0f))
        assertFalse(shouldDiscard(offsetPx = 100f, maxOffsetPx = 0f))
    }

    @Test
    fun `untouched handle does not discard`() {
        assertFalse(shouldDiscard(offsetPx = 0f, maxOffsetPx = 100f))
    }
}
