package dev.kalebjs.speakr.recorder.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kalebjs.speakr.recorder.R
import dev.kalebjs.speakr.recorder.ai.AiModel

/** Searchable picker over the provider's live model catalog. */
@Composable
internal fun ModelPickerDialog(
    models: List<AiModel>,
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ai_pick_model)) },
        text = {
            ModelPickerContent(
                models = models,
                selected = selected,
                onSelect = onSelect,
                onDismiss = onDismiss,
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun ModelPickerContent(
    models: List<AiModel>,
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val needle = query.trim()
    val filtered = if (needle.isEmpty()) {
        models
    } else {
        models.filter {
            it.id.contains(needle, ignoreCase = true) || it.label.contains(needle, ignoreCase = true)
        }
    }

    Column {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.ai_search_models)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        if (filtered.isEmpty()) {
            Text(
                text = stringResource(R.string.ai_models_no_match),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                items(filtered, key = { it.id }) { item ->
                    ListItem(
                        supportingContent = {
                            if (item.label != item.id) {
                                Text(item.id, style = MaterialTheme.typography.bodySmall)
                            }
                        },
                        trailingContent = {
                            if (item.id == selected) {
                                Icon(LucideIcons.check, contentDescription = null)
                            }
                        },
                        modifier = Modifier.clickable {
                            onSelect(item.id)
                            onDismiss()
                        },
                    ) {
                        Text(item.label)
                    }
                }
            }
        }
    }
}
