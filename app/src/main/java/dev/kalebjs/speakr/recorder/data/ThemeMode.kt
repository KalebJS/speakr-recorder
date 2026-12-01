package dev.kalebjs.speakr.recorder.data

/** User-selected theme; [ThemeMode.SYSTEM] tracks the device's light/dark setting. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Resolves a concrete dark/light choice for the UI. */
fun ThemeMode.isDark(systemDark: Boolean): Boolean = when (this) {
    ThemeMode.SYSTEM -> systemDark
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}
