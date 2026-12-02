package dev.kalebjs.speakr.recorder.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kalebjs.speakr.recorder.MainViewModel
import dev.kalebjs.speakr.recorder.R
import dev.kalebjs.speakr.recorder.ai.AiProvider
import dev.kalebjs.speakr.recorder.ai.isSetupComplete

/**
 * AI provider setup inside the settings screen. All edits live in [form] and
 * are committed by the screen's single floating Save button; this section has
 * no save action of its own.
 */
@Composable
internal fun AiSettingsSection(vm: MainViewModel, form: AiFormState, modifier: Modifier = Modifier) {
    val provider = AiProvider.fromStored(form.providerName)
    val models = if (vm.aiSetup.modelsProvider == provider) vm.aiSetup.models else emptyList()
    val fieldsComplete = provider != null && provider.isSetupComplete(form.apiKey, form.model, form.baseUrl)

    // Any edit invalidates the previous "test passed" result; a provider switch
    // also drops the old model catalog.
    LaunchedEffect(form.enabled, form.providerName, form.apiKey, form.model, form.baseUrl) {
        vm.aiSetup.resetTest()
    }
    LaunchedEffect(form.providerName) {
        vm.aiSetup.resetModels()
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AiSectionHeader()
        AiEnableSwitch(form)
        AiProviderPicker(form)
        if (provider != null) {
            AiProviderFields(vm = vm, form = form, provider = provider, models = models)
            when {
                !fieldsComplete -> Text(
                    text = stringResource(R.string.ai_incomplete),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )

                !form.enabled -> Text(
                    text = stringResource(R.string.ai_enable_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        Text(
            text = stringResource(R.string.ai_privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (form.pickerOpen) {
        ModelPickerDialog(
            models = models,
            selected = form.model,
            onSelect = { form.model = it },
            onDismiss = { form.pickerOpen = false },
        )
    }
}

@Composable
private fun AiSectionHeader() {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.ai_settings_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(R.string.ai_settings_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AiEnableSwitch(form: AiFormState) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.ai_enable),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = stringResource(R.string.ai_enable_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = form.enabled, onCheckedChange = { form.enabled = it })
    }
}

@Composable
private fun AiProviderPicker(form: AiFormState) {
    val provider = AiProvider.fromStored(form.providerName)
    var expanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.ai_provider),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = provider?.displayName ?: stringResource(R.string.ai_provider_off),
                    modifier = Modifier.weight(1f),
                )
                Icon(LucideIcons.chevronDown, contentDescription = null)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.ai_provider_off)) },
                    onClick = {
                        form.providerName = ""
                        expanded = false
                    },
                )
                AiProvider.entries.forEach { entry ->
                    DropdownMenuItem(
                        text = { Text(entry.displayName) },
                        onClick = {
                            if (form.providerName != entry.name) {
                                // Choosing a provider is intent to use it; leaving the
                                // master switch off here is the trap that made the AI
                                // tab look broken. The switch stays editable.
                                form.model = ""
                                form.enabled = true
                            }
                            form.providerName = entry.name
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}
