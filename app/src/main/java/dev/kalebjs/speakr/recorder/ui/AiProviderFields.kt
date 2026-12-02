package dev.kalebjs.speakr.recorder.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.kalebjs.speakr.recorder.MainViewModel
import dev.kalebjs.speakr.recorder.R
import dev.kalebjs.speakr.recorder.ai.AiModel
import dev.kalebjs.speakr.recorder.ai.AiProvider
import dev.kalebjs.speakr.recorder.ai.isSetupComplete

/** Credential, base URL, model, and verification controls for one provider. */
@Composable
internal fun AiProviderFields(vm: MainViewModel, form: AiFormState, provider: AiProvider, models: List<AiModel>) {
    if (provider == AiProvider.OLLAMA) {
        OutlinedTextField(
            value = form.baseUrl,
            onValueChange = { form.baseUrl = it },
            label = { Text(stringResource(R.string.ai_ollama_url)) },
            placeholder = { Text(stringResource(R.string.ai_ollama_url_placeholder)) },
            supportingText = { Text(stringResource(R.string.ai_ollama_url_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    OutlinedTextField(
        value = form.apiKey,
        onValueChange = { form.apiKey = it },
        label = {
            Text(
                stringResource(
                    if (provider.requiresKey) R.string.ai_api_key else R.string.ai_api_key_optional,
                ),
            )
        },
        visualTransformation = PasswordVisualTransformation(),
        supportingText = { Text(stringResource(R.string.ai_api_key_hint, provider.displayName)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )

    OutlinedTextField(
        value = form.model,
        onValueChange = { form.model = it },
        label = { Text(stringResource(R.string.ai_model)) },
        supportingText = { Text(stringResource(R.string.ai_model_hint)) },
        singleLine = true,
        trailingIcon = {
            if (models.isNotEmpty()) {
                IconButton(onClick = { form.pickerOpen = true }) {
                    Icon(
                        imageVector = LucideIcons.chevronDown,
                        contentDescription = stringResource(R.string.ai_pick_model),
                    )
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )

    AiModelActions(vm = vm, form = form, provider = provider, models = models)
    AiTestActions(vm = vm, form = form, provider = provider)
}

@Composable
private fun AiModelActions(vm: MainViewModel, form: AiFormState, provider: AiProvider, models: List<AiModel>) {
    val setup = vm.aiSetup
    val failure = setup.modelsFailure
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = { setup.loadModels(provider, form.apiKey, form.baseUrl) },
            enabled = !setup.modelsLoading && (!provider.requiresKey || form.apiKey.isNotBlank()),
        ) {
            Text(
                stringResource(
                    if (setup.modelsLoading) R.string.ai_loading_models else R.string.ai_load_models,
                ),
            )
        }
        if (setup.modelsLoading) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        }
        when {
            failure != null -> Text(
                text = aiFailureMessage(failure),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
            )

            setup.modelsLoaded && setup.modelsProvider == provider && models.isEmpty() -> Text(
                text = stringResource(R.string.ai_models_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun AiTestActions(vm: MainViewModel, form: AiFormState, provider: AiProvider) {
    val setup = vm.aiSetup
    val complete = provider.isSetupComplete(form.apiKey, form.model, form.baseUrl)
    val failure = setup.testFailure
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(
            onClick = { setup.testConnection(provider, form.apiKey, form.model, form.baseUrl) },
            enabled = complete && !setup.testing,
        ) {
            Text(
                stringResource(
                    if (setup.testing) R.string.ai_testing else R.string.ai_test,
                ),
            )
        }
        when {
            setup.testOk -> Text(
                text = stringResource(R.string.ai_test_ok),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )

            failure != null -> Text(
                text = aiFailureMessage(failure),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
