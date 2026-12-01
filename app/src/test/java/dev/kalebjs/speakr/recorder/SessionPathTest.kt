package dev.kalebjs.speakr.recorder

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
}
