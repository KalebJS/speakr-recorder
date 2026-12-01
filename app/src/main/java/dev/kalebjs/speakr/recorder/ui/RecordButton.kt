package dev.kalebjs.speakr.recorder.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kalebjs.speakr.recorder.R

@Composable
internal fun RecordButton(
    recording: Boolean,
    paused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val size by animateFloatAsState(
        targetValue = if (recording && !paused) 84f else 96f,
        animationSpec = tween(250), label = "size"
    )
    val color by animateColorAsState(
        targetValue = when {
            recording && !paused -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(250), label = "color"
    )
    val description = stringResource(
        when {
            recording && !paused -> R.string.cd_record_pause
            paused -> R.string.cd_record_resume
            else -> R.string.cd_record_start
        }
    )
    Box(
        modifier = modifier
            .size(size.dp)
            .semantics { contentDescription = description }
            .background(color, CircleShape)
            .border(4.dp, MaterialTheme.colorScheme.surfaceVariant, CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        when {
            // Recording: white square = pause glyph
            recording && !paused -> Box(
                Modifier
                    .size(24.dp)
                    .background(MaterialTheme.colorScheme.onError, RoundedCornerShape(5.dp))
            )
            // Paused: revert to the original record-style circle; the text
            // underneath ("Paused — tap to resume") carries the state.
            paused || (!recording) -> Box(
                Modifier
                    .size(34.dp)
                    .background(MaterialTheme.colorScheme.onPrimary, CircleShape)
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun RecordButtonPreview() {
    SpeakrTheme {
        Row(
            modifier = Modifier.padding(24.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RecordButton(recording = false, paused = false, onClick = {})
            RecordButton(recording = true, paused = false, onClick = {})
            RecordButton(recording = true, paused = true, onClick = {})
        }
    }
}
