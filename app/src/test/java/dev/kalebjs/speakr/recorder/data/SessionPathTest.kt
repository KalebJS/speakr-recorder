package dev.kalebjs.speakr.recorder.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionPathTest {

    @Test
    fun `stale send does not clear a newer session`() {
        val s = SessionPath()
        s.set("/rec/A.m4a")
        s.set("/rec/B.m4a") // new recording started while A was still uploading
        assertFalse(s.clear("/rec/A.m4a"))
        assertEquals("/rec/B.m4a", s.value)
    }

    @Test
    fun `matching send clears the session`() {
        val s = SessionPath()
        s.set("/rec/A.m4a")
        assertTrue(s.clear("/rec/A.m4a"))
        assertNull(s.value)
    }

    @Test
    fun `force clear ends the session`() {
        val s = SessionPath()
        s.set("/rec/A.m4a")
        assertTrue(s.clear())
        assertNull(s.value)
    }

    @Test
    fun `clearing the same path twice is idempotent`() {
        val s = SessionPath()
        s.set("/rec/A.m4a")
        assertTrue(s.clear("/rec/A.m4a"))
        assertFalse(s.clear("/rec/A.m4a"))
        assertNull(s.value)
    }

    @Test
    fun `set after clear is honoured`() {
        val s = SessionPath()
        s.set("/rec/A.m4a")
        assertTrue(s.clear("/rec/A.m4a"))
        s.set("/rec/B.m4a")
        assertFalse(s.clear("/rec/A.m4a"))
        assertEquals("/rec/B.m4a", s.value)
    }

    @Test
    fun `force clear discards whatever path is current`() {
        val s = SessionPath()
        s.set("/rec/B.m4a")
        assertTrue(s.clear())
        assertNull(s.value)
    }

    @Test
    fun `a concurrent clear cannot wipe a newer session`() {
        repeat(200) {
            val s = SessionPath()
            s.set("/rec/A.m4a")
            val clear = Thread { s.clear("/rec/A.m4a") }
            clear.start()
            s.set("/rec/B.m4a")
            clear.join()
            // Either A was cleared before B was set, or the clear was rejected.
            // A torn read-check-write would leave null here.
            assertEquals("/rec/B.m4a", s.value)
        }
    }
}
