package dev.kalebjs.speakr.recorder.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecorderControllerTest {

    @Test
    fun `start resets every per-session field`() {
        val controller = RecorderController()
        controller.onTick(12)
        controller.onLevel(0.4)
        controller.onTranscription("old words")
        controller.clearSessionPath()

        controller.onStarted("/rec/a.m4a")

        val state = controller.state.value
        assertTrue(state.recording)
        assertFalse(state.paused)
        assertEquals(0, state.elapsedSeconds)
        assertEquals(0.0, state.level, 0.0)
        assertEquals("", state.transcript)
        assertEquals("/rec/a.m4a", state.pendingPath)
        assertEquals("/rec/a.m4a", controller.currentSessionPath())
    }

    @Test
    fun `a stale send cannot clear a newer session path`() {
        val controller = RecorderController()
        controller.onStarted("/rec/a.m4a")
        controller.setSessionPath("/rec/b.m4a")

        assertFalse(controller.clearSessionPath("/rec/a.m4a"))
        assertEquals("/rec/b.m4a", controller.state.value.pendingPath)
        assertEquals("/rec/b.m4a", controller.currentSessionPath())
    }

    @Test
    fun `matching clear drops the path from state and holder`() {
        val controller = RecorderController()
        controller.onStarted("/rec/a.m4a")

        assertTrue(controller.clearSessionPath("/rec/a.m4a"))
        assertNull(controller.state.value.pendingPath)
        assertNull(controller.currentSessionPath())
    }

    @Test
    fun `finish keeps the pending path for review`() {
        val controller = RecorderController()
        controller.onStarted("/rec/a.m4a")

        controller.onFinished()

        assertFalse(controller.state.value.recording)
        assertFalse(controller.state.value.paused)
        assertEquals("/rec/a.m4a", controller.state.value.pendingPath)
    }

    @Test
    fun `timer state is set, ticked, and cleared independently`() {
        val controller = RecorderController()
        controller.onStarted("/rec/a.m4a")

        controller.onTimerSet(totalSeconds = 1_800, remainingSeconds = 1_800)
        assertEquals(1_800L, controller.state.value.timerTotalSeconds)
        assertEquals(1_800L, controller.state.value.timerRemainingSeconds)

        controller.onTimerTick(1_799)
        assertEquals(1_800L, controller.state.value.timerTotalSeconds)
        assertEquals(1_799L, controller.state.value.timerRemainingSeconds)

        controller.onTimerCleared()
        assertNull(controller.state.value.timerTotalSeconds)
        assertNull(controller.state.value.timerRemainingSeconds)
    }

    @Test
    fun `start resets a timer left over from a previous session`() {
        val controller = RecorderController()
        controller.onStarted("/rec/a.m4a")
        controller.onTimerSet(totalSeconds = 300, remainingSeconds = 120)

        controller.onStarted("/rec/b.m4a")

        assertNull(controller.state.value.timerTotalSeconds)
        assertNull(controller.state.value.timerRemainingSeconds)
    }

    @Test
    fun `finish clears the timer`() {
        val controller = RecorderController()
        controller.onStarted("/rec/a.m4a")
        controller.onTimerSet(totalSeconds = 300, remainingSeconds = 120)

        controller.onFinished()

        assertNull(controller.state.value.timerTotalSeconds)
        assertNull(controller.state.value.timerRemainingSeconds)
    }
}
