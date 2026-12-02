package dev.kalebjs.speakr.recorder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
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
    // surviving rotation for the session they belong to. One tag per recording.
    var selectedId by rememberSaveable(path) { mutableStateOf<Long?>(null) }
    val selectedTag = selectedId?.let { id -> tags.firstOrNull { it.id == id } }

    // A tag removed on the server must not linger as an invisible selection.
    LaunchedEffect(tags) {
        if (selectedId != null && tags.isNotEmpty() && tags.none { it.id == selectedId }) {
            selectedId = null
        }
    }

    SubmissionDrawerContent(
        recording = recording,
        paused = paused,
        uploading = uploading,
        enabled = path != null,
        tags = tags,
        elapsed = elapsed,
        selectedTag = selectedTag,
        onSelect = { selectedId = it.id },
        onClear = { selectedId = null },
        onSubmit = { onSubmit(listOfNotNull(selectedId)) },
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
    selectedTag: Tag?,
    onSelect: (Tag) -> Unit,
    onClear: () -> Unit,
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

        TagColorPicker(
            tags = tags,
            selectedTag = selectedTag,
            onSelect = onSelect,
            onClear = onClear,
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
        SlideToDiscard(
            enabled = enabled && !uploading && (!recording || paused),
            onDiscard = onDiscard,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * The drawer's tag section, previewed in its picked state. The picker itself
 * is exercised by the TagColorPicker previews.
 */
@Preview(showBackground = true)
@Composable
private fun SubmissionDrawerPreview() {
    val tags = listOf(
        Tag(id = 1, name = "Work", color = "#FF8A00"),
        Tag(id = 2, name = "Personal", color = null),
    )
    SpeakrTheme {
        SubmissionDrawerContent(
            recording = true,
            paused = true,
            uploading = false,
            enabled = true,
            tags = tags,
            elapsed = 42,
            selectedTag = tags[0],
            onSelect = {},
            onClear = {},
            onSubmit = {},
            onDiscard = {},
        )
    }
}
