package dev.kalebjs.speakr.recorder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kalebjs.speakr.recorder.App
import dev.kalebjs.speakr.recorder.R
import dev.kalebjs.speakr.recorder.data.Tag
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
internal fun SubmissionDrawer(
    recording: Boolean,
    paused: Boolean,
    uploading: Boolean,
    path: String?,
    tags: List<Tag>,
    onSubmit: (List<Long>) -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val elapsedFlow = remember {
        App.recorder.state
            .map { it.elapsedSeconds }
            .distinctUntilChanged()
    }
    val initialElapsed = remember { App.recorder.state.value.elapsedSeconds }
    val elapsed by elapsedFlow.collectAsStateWithLifecycle(initialElapsed)
    // Keyed on the recording so selections never leak between sessions, while
    // surviving rotation for the session they belong to.
    var selected by rememberSaveable(path) { mutableStateOf(emptyList<Long>()) }
    SubmissionDrawerContent(
        recording = recording,
        paused = paused,
        uploading = uploading,
        enabled = path != null,
        tags = tags,
        elapsed = elapsed,
        selected = selected,
        onToggle = { tag ->
            selected = if (tag.id in selected) selected - tag.id else selected + tag.id
        },
        onSubmit = { onSubmit(selected) },
        onDiscard = onDiscard,
        modifier = modifier,
    )
}

@Composable
private fun SubmissionDrawerContent(
    recording: Boolean,
    paused: Boolean,
    uploading: Boolean,
    enabled: Boolean,
    tags: List<Tag>,
    elapsed: Long,
    selected: List<Long>,
    onToggle: (Tag) -> Unit,
    onSubmit: () -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (recording && !paused) {
                Box(
                    Modifier
                        .size(10.dp)
                        .background(MaterialTheme.colorScheme.error, CircleShape),
                )
                Spacer(Modifier.width(10.dp))
            }
            Text(
                when {
                    recording && !paused ->
                        stringResource(R.string.drawer_recording, formatElapsed(elapsed))
                    recording && paused ->
                        stringResource(R.string.drawer_paused, formatElapsed(elapsed))
                    else -> stringResource(R.string.drawer_ready)
                },
                style = MaterialTheme.typography.titleMedium,
            )
        }

        Text(
            when {
                recording && !paused -> stringResource(R.string.drawer_recording_body)
                recording && paused -> stringResource(R.string.drawer_paused_body)
                uploading -> stringResource(R.string.drawer_uploading)
                else -> stringResource(R.string.drawer_pick_tags)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        TagChipRow(
            tags = tags,
            selected = selected,
            onToggle = onToggle,
        )

        Button(
            onClick = onSubmit,
            enabled = enabled && !uploading && (!recording || paused),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            if (uploading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.drawer_uploading))
            } else {
                Text(
                    when {
                        recording && !paused -> stringResource(R.string.drawer_stop_to_send)
                        recording && paused -> stringResource(R.string.drawer_finish_and_send)
                        else -> stringResource(R.string.drawer_send)
                    },
                )
            }
        }
        OutlinedButton(
            onClick = onDiscard,
            enabled = enabled && !uploading && (!recording || paused),
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Text(
                stringResource(R.string.drawer_discard),
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/** Flowing chip layout — wraps naturally, no ragged fixed rows. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagChipRow(tags: List<Tag>, selected: List<Long>, onToggle: (Tag) -> Unit) {
    if (tags.isEmpty()) {
        Text(
            stringResource(R.string.drawer_no_tags),
            style = MaterialTheme.typography.bodySmall,
        )
        return
    }
    FlowRow {
        tags.forEach { tag ->
            val isSel = selected.contains(tag.id)
            val bg = if (isSel) {
                parseTagColor(tag.color) ?: MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
            val fg = if (isSel) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
            val description = stringResource(R.string.cd_tag_chip, tag.name)
            Box(
                modifier = Modifier
                    .padding(end = 8.dp, bottom = 8.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(bg)
                    .toggleable(
                        value = isSel,
                        role = Role.Checkbox,
                        onValueChange = { onToggle(tag) },
                    )
                    .semantics { contentDescription = description }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(tag.name, color = fg, fontSize = 14.sp)
            }
        }
    }
}

private fun parseTagColor(hex: String?): Color? {
    if (hex == null || !hex.startsWith("#") || hex.length < 7) return null
    return try {
        Color(hex.toColorInt())
    } catch (_: Exception) {
        null
    }
}

@Preview(showBackground = true)
@Composable
private fun SubmissionDrawerPreview() {
    SpeakrTheme {
        SubmissionDrawerContent(
            recording = true,
            paused = true,
            uploading = false,
            enabled = true,
            tags = listOf(
                Tag(id = 1, name = "Work", color = "#FF8A00"),
                Tag(id = 2, name = "Personal", color = null),
            ),
            elapsed = 42,
            selected = listOf(1L),
            onToggle = {},
            onSubmit = {},
            onDiscard = {},
        )
    }
}
