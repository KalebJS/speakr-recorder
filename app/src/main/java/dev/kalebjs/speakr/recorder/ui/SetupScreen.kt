package dev.kalebjs.speakr.recorder.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kalebjs.speakr.recorder.App
import dev.kalebjs.speakr.recorder.MainViewModel
import dev.kalebjs.speakr.recorder.R
import dev.kalebjs.speakr.recorder.data.ThemeMode
import dev.kalebjs.speakr.recorder.net.SpeakrApi

@Composable
fun SetupScreen(vm: MainViewModel, onDone: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    val settings by App.settings.state.collectAsStateWithLifecycle()
    var url by remember { mutableStateOf(settings.serverUrl) }
    var token by remember { mutableStateOf(settings.apiToken) }

    val testing = vm.testing.value
    val testResult = vm.testResult.value
    val testError = vm.testError.value
    val invalidUrlMessage = stringResource(R.string.setup_invalid)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            stringResource(R.string.setup_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            stringResource(R.string.setup_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text(stringResource(R.string.setup_server_url)) },
            placeholder = { Text(stringResource(R.string.setup_server_url_placeholder)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        if (url.trim().startsWith("http://", ignoreCase = true)) {
            Text(
                stringResource(R.string.setup_http_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        OutlinedTextField(
            value = token,
            onValueChange = { token = it },
            label = { Text(stringResource(R.string.setup_api_token)) },
            placeholder = { Text(stringResource(R.string.setup_api_token_placeholder)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = {
                    if (SpeakrApi.baseUrlOk(url.trim()) && token.isNotBlank()) {
                        vm.testConnection(url, token)
                    } else {
                        vm.testError.value = invalidUrlMessage
                    }
                },
                enabled = !testing,
            ) {
                Text(
                    stringResource(
                        if (testing) R.string.setup_testing else R.string.setup_test,
                    ),
                )
            }
            when {
                testResult != null -> Text(
                    testResult,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium,
                )
                testError != null -> Text(
                    testError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        // GitHub self-update auto-check (default ON, persisted immediately).
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.setup_auto_update),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    stringResource(R.string.setup_auto_update_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = settings.autoUpdate,
                onCheckedChange = { App.settings.setAutoUpdate(it) },
            )
        }

        // Appearance: System follows the device, Light/Dark override it.
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.setup_theme),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                stringResource(R.string.setup_theme_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = settings.themeMode == mode,
                        onClick = { App.settings.setThemeMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                        label = { Text(stringResource(mode.labelRes())) },
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Button(
            onClick = {
                App.settings.setServerUrl(url)
                App.settings.setApiToken(token)
                vm.refreshTags()
                onDone()
            },
            enabled = url.isNotBlank() && token.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Text(stringResource(R.string.setup_save))
        }

        TextButton(onClick = onCancel, enabled = settings.isConfigured) {
            Text(stringResource(R.string.action_cancel))
        }

        Text(
            stringResource(R.string.setup_token_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@StringRes
private fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.setup_theme_system
    ThemeMode.LIGHT -> R.string.setup_theme_light
    ThemeMode.DARK -> R.string.setup_theme_dark
}
