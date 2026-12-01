package dev.kalebjs.speakr.recorder.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeModeTest {

    @Test
    fun `system follows the device`() {
        assertTrue(ThemeMode.SYSTEM.isDark(systemDark = true))
        assertFalse(ThemeMode.SYSTEM.isDark(systemDark = false))
    }

    @Test
    fun `light ignores the device`() {
        assertFalse(ThemeMode.LIGHT.isDark(systemDark = true))
    }

    @Test
    fun `dark ignores the device`() {
        assertTrue(ThemeMode.DARK.isDark(systemDark = false))
    }
}
