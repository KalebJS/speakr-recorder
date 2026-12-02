package dev.kalebjs.speakr.recorder.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Editable AI settings, hoisted into the settings screen and committed by its
 * single floating Save button. The API key intentionally lives only in memory
 * until Save: it is a secret, so it should not be written to storage per
 * keystroke, and it is not rememberSaveable because saved instance state is not
 * encrypted either.
 */
internal class AiFormState(enabled: Boolean, providerName: String, apiKey: String, model: String, baseUrl: String) {
    var enabled by mutableStateOf(enabled)
    var providerName by mutableStateOf(providerName)
    var apiKey by mutableStateOf(apiKey)
    var model by mutableStateOf(model)
    var baseUrl by mutableStateOf(baseUrl)
    var pickerOpen by mutableStateOf(false)
}
