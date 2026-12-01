package dev.kalebjs.speakr.recorder.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kalebjs.speakr.recorder.App
import dev.kalebjs.speakr.recorder.R
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private const val LIVE_CAPTION_WORDS = 14
private val LIVE_CAPTION_HEIGHT = 48.dp
private val WHITESPACE = Regex("\\s+")

/**
 * Live transcription caption between the waveform and the record button: the
 * newest ~14 words of the rolling transcript, newest at full opacity and older
 * words progressively faded (1.0 → 0.55 → 0.3 → 0.16), like a live caption.
 * The slot is always reserved so text arriving never moves the timer or
 * record button. Tapping the caption opens the full live transcript page.
 */
@Composable
internal fun LiveCaption(visible: Boolean, onOpenTranscript: () -> Unit, modifier: Modifier = Modifier) {
    // Collected here so transcript updates recompose only the caption.
    val transcriptFlow = remember {
        App.recorder.state
            .map { it.transcript }
            .distinctUntilChanged()
    }
    val initialTranscript = remember { App.recorder.state.value.transcript }
    val transcript by transcriptFlow.collectAsStateWithLifecycle(initialTranscript)
    LiveCaptionContent(
        transcript = transcript,
        visible = visible,
        onOpenTranscript = onOpenTranscript,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveCaptionContent(
    transcript: String,
    visible: Boolean,
    onOpenTranscript: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val words = remember(transcript) {
        transcript.trim().split(WHITESPACE).filter { it.isNotEmpty() }
    }
    val openLabel = stringResource(R.string.cd_open_transcript)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(LIVE_CAPTION_HEIGHT)
            .clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visible = visible && words.isNotEmpty(),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {}
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = openLabel,
                        onClick = onOpenTranscript,
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val start = (words.size - LIVE_CAPTION_WORDS).coerceAtLeast(0)
                val color = MaterialTheme.colorScheme.onSurfaceVariant
                val style = MaterialTheme.typography.bodyMedium
                for (i in start until words.size) {
                    val age = words.size - 1 - i // 0 = newest word
                    val alpha = when {
                        age == 0 -> 1f
                        age == 1 -> 0.55f
                        age == 2 -> 0.3f
                        else -> 0.16f
                    }
                    Text(
                        text = words[i],
                        style = style,
                        color = color,
                        modifier = Modifier
                            .alpha(alpha)
                            .padding(horizontal = 3.dp),
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun LiveCaptionPreview() {
    SpeakrTheme {
        LiveCaptionContent(
            transcript = "this is what a live caption looks like while you are recording",
            visible = true,
            onOpenTranscript = {},
            modifier = Modifier.padding(vertical = 24.dp),
        )
    }
}
