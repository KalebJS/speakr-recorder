package dev.kalebjs.speakr.recorder.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** User-visible configuration. Immutable so Compose can observe it as state. */
data class Settings(
    val serverUrl: String = "",
    val apiToken: String = "",
    val autoUpdate: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
) {
    val isConfigured: Boolean get() = serverUrl.isNotEmpty() && apiToken.isNotEmpty()
}

/**
 * Encrypted settings storage with observable state.
 *
 * Reading the backing EncryptedSharedPreferences can legitimately fail after a
 * device restore: the file is restored but the Keystore master key is not. The
 * old code crashed on first read. Here the unreadable file is deleted once and
 * recreated empty, so the app starts in "not configured" instead of dying.
 */
class SettingsRepository(private val context: Context) {

    private var prefs: SharedPreferences = openOrRecreate()

    private val _state = MutableStateFlow(restore())
    val state: StateFlow<Settings> = _state.asStateFlow()

    val current: Settings get() = _state.value

    val serverUrl: String get() = current.serverUrl
    val apiToken: String get() = current.apiToken
    val autoUpdate: Boolean get() = current.autoUpdate
    val themeMode: ThemeMode get() = current.themeMode
    val isConfigured: Boolean get() = current.isConfigured

    fun setServerUrl(url: String) {
        val normalized = url.trim().trimEnd('/')
        prefs.edit { putString(KEY_SERVER_URL, normalized) }
        _state.value = _state.value.copy(serverUrl = normalized)
    }

    fun setApiToken(token: String) {
        val trimmed = token.trim()
        prefs.edit { putString(KEY_API_TOKEN, trimmed) }
        _state.value = _state.value.copy(apiToken = trimmed)
    }

    fun setAutoUpdate(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AUTO_UPDATE, enabled) }
        _state.value = _state.value.copy(autoUpdate = enabled)
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit { putString(KEY_THEME_MODE, mode.name) }
        _state.value = _state.value.copy(themeMode = mode)
    }

    private fun restore(): Settings = try {
        readSettings()
    } catch (_: Exception) {
        // Values could not be decrypted: drop the file and start clean.
        resetStorage()
        Settings()
    }

    private fun readSettings(): Settings = Settings(
        serverUrl = prefs.getString(KEY_SERVER_URL, "").orEmpty(),
        apiToken = prefs.getString(KEY_API_TOKEN, "").orEmpty(),
        autoUpdate = prefs.getBoolean(KEY_AUTO_UPDATE, true),
        themeMode = readThemeMode(),
    )

    private fun readThemeMode(): ThemeMode {
        val stored = prefs.getString(KEY_THEME_MODE, null)
        return ThemeMode.entries.firstOrNull { it.name == stored } ?: ThemeMode.SYSTEM
    }

    private fun resetStorage() {
        context.deleteSharedPreferences(PREFS_NAME)
        prefs = openOrRecreate()
    }

    private fun openOrRecreate(): SharedPreferences = try {
        create()
    } catch (_: Exception) {
        context.deleteSharedPreferences(PREFS_NAME)
        create()
    }

    private fun create(): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    private companion object {
        const val PREFS_NAME = "speakr_settings"
        const val KEY_SERVER_URL = "server_url"
        const val KEY_API_TOKEN = "api_token"
        const val KEY_AUTO_UPDATE = "auto_update"
        const val KEY_THEME_MODE = "theme_mode"
    }
}
