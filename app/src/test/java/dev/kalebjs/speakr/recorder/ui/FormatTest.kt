package dev.kalebjs.speakr.recorder.ui

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.Locale

class FormatTest {

    private lateinit var defaultLocale: Locale

    @Before
    fun pinLocale() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun restoreLocale() {
        Locale.setDefault(defaultLocale)
    }

    @Test
    fun `zero seconds`() {
        assertEquals("00:00", formatElapsed(0))
    }

    @Test
    fun `just under a minute`() {
        assertEquals("00:59", formatElapsed(59))
    }

    @Test
    fun `exactly one minute`() {
        assertEquals("01:00", formatElapsed(60))
    }

    @Test
    fun `just under an hour`() {
        assertEquals("59:59", formatElapsed(3_599))
    }

    @Test
    fun `exactly one hour`() {
        assertEquals("1:00:00", formatElapsed(3_600))
    }

    @Test
    fun `hours minutes and seconds`() {
        assertEquals("1:01:01", formatElapsed(3_661))
    }

    @Test
    fun `ten hours`() {
        assertEquals("10:00:00", formatElapsed(36_000))
    }
}
