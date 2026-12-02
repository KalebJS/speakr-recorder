package dev.kalebjs.speakr.recorder.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dev.kalebjs.speakr.recorder.ai.AiProvider
import dev.kalebjs.speakr.recorder.ai.isSetupComplete
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** User-visible configuration. Immutable so Compose can observe it as state. */
data class Settings(
    val serverUrl: String = "",
    val apiToken: String = "",
    val autoUpdate: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val aiEnabled: Boolean = false,
    val aiProvider: AiProvider? = null,
    val aiApiKey: String = "",
    val aiModel: String = "",
    val aiBaseUrlOverride: String = "",
) {
    val isConfigured: Boolean get() = serverUrl.isNotEmpty() && apiToken.isNotEmpty()

    /** True when the AI tab should be available. Ollama needs no key. */
    val aiConfigured: Boolean
        get() = aiEnabled &&
            aiProvider?.isSetupComplete(aiApiKey, aiModel, aiBaseUrlOverride) == true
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

    /**
     * Persist the whole AI block at once. The API key is a secret, so the setup
     * screen only commits it when the user taps Save, not on every keystroke.
     */
    fun setAiConfig(enabled: Boolean, provider: AiProvider?, apiKey: String, model: String, baseUrlOverride: String) {
        val trimmedKey = apiKey.trim()
        val trimmedModel = model.trim()
        val trimmedBase = baseUrlOverride.trim()
        prefs.edit {
            putBoolean(KEY_AI_ENABLED, enabled)
            putString(KEY_AI_PROVIDER, provider?.name)
            putString(KEY_AI_API_KEY, trimmedKey)
            putString(KEY_AI_MODEL, trimmedModel)
            putString(KEY_AI_BASE_URL, trimmedBase)
        }
        _state.value = _state.value.copy(
            aiEnabled = enabled,
            aiProvider = provider,
            aiApiKey = trimmedKey,
            aiModel = trimmedModel,
            aiBaseUrlOverride = trimmedBase,
        )
    }

    private fun restore(): Settings = try {
        readSettings()
    } catch (_: Exception) {
        // Values could not be decrypted: drop the file and start clean.
        resetStorage()
        Settings()
    }

    private fun readSettings(): Settings {
        val storedTheme = prefs.getString(KEY_THEME_MODE, null)
        return Settings(
            serverUrl = prefs.getString(KEY_SERVER_URL, "").orEmpty(),
            apiToken = prefs.getString(KEY_API_TOKEN, "").orEmpty(),
            autoUpdate = prefs.getBoolean(KEY_AUTO_UPDATE, true),
            themeMode = ThemeMode.entries.firstOrNull { it.name == storedTheme } ?: ThemeMode.SYSTEM,
            aiEnabled = prefs.getBoolean(KEY_AI_ENABLED, false),
            aiProvider = AiProvider.fromStored(prefs.getString(KEY_AI_PROVIDER, null)),
            aiApiKey = prefs.getString(KEY_AI_API_KEY, "").orEmpty(),
            aiModel = prefs.getString(KEY_AI_MODEL, "").orEmpty(),
            aiBaseUrlOverride = prefs.getString(KEY_AI_BASE_URL, "").orEmpty(),
        )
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
        const val KEY_AI_ENABLED = "ai_enabled"
        const val KEY_AI_PROVIDER = "ai_provider"
        const val KEY_AI_API_KEY = "ai_api_key"
        const val KEY_AI_MODEL = "ai_model"
        const val KEY_AI_BASE_URL = "ai_base_url"
    }
}
