package dev.kalebjs.speakr.recorder.ui

import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kalebjs.speakr.recorder.App
import dev.kalebjs.speakr.recorder.R
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** How close to the bottom still counts as "following the newest words". */
private val FOLLOW_THRESHOLD = 48.dp

private data class TranscriptStatus(val recording: Boolean, val paused: Boolean, val elapsed: Long)

/**
 * Full-screen live transcript for the current recording: the complete text
 * recognized so far, updating as speech arrives. Pinned to the newest words
 * until the reader scrolls up, at which point a "jump to latest" control
 * appears; scrolling back to the bottom (or tapping it) resumes following.
 */
@Composable
internal fun LiveTranscriptPage(
    recording: Boolean,
    paused: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler {
        Log.i(BACK_DEBUG_TAG, "system back")
        onBack()
    }

    // Collected separately so a new wave/level sample never invalidates this
    // page, and elapsed seconds only invalidate the header's parent.
    val transcriptFlow = remember {
        App.recorder.state
            .map { it.transcript }
            .distinctUntilChanged()
    }
    val initialTranscript = remember { App.recorder.state.value.transcript }
    val transcript by transcriptFlow.collectAsStateWithLifecycle(initialTranscript)

    val elapsedFlow = remember {
        App.recorder.state
            .map { it.elapsedSeconds }
            .distinctUntilChanged()
    }
    val initialElapsed = remember { App.recorder.state.value.elapsedSeconds }
    val elapsed by elapsedFlow.collectAsStateWithLifecycle(initialElapsed)

    LiveTranscriptPageContent(
        transcript = transcript,
        status = TranscriptStatus(recording = recording, paused = paused, elapsed = elapsed),
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
private fun LiveTranscriptPageContent(
    transcript: String,
    status: TranscriptStatus,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(R.string.transcript_title)
    Surface(
        modifier = modifier
            .fillMaxSize()
            .blockTouches()
            .semantics { paneTitle = title },
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TranscriptHeader(status = status, onBack = onBack)
            HorizontalDivider()
            TranscriptBody(
                transcript = transcript,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun TranscriptHeader(status: TranscriptStatus, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(top = 8.dp, bottom = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TranscriptBackButton(onBack = onBack)
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (status.recording && !status.paused) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .background(MaterialTheme.colorScheme.error, CircleShape),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = when {
                        status.recording && !status.paused ->
                            stringResource(R.string.transcript_status_live, formatElapsed(status.elapsed))
                        status.paused ->
                            stringResource(R.string.transcript_status_paused, formatElapsed(status.elapsed))
                        else -> formatElapsed(status.elapsed)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = stringResource(R.string.transcript_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.transcript_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TranscriptBackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(
        onClick = {
            Log.i(BACK_DEBUG_TAG, "transcript-back clicked")
            onBack()
        },
        modifier = modifier
            .systemGestureExclusion()
            .logBackPointerEvents("transcript-back"),
    ) {
        Icon(
            imageVector = LucideIcons.arrowLeft,
            contentDescription = stringResource(R.string.action_back),
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun TranscriptBody(transcript: String, modifier: Modifier = Modifier) {
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val followThreshold = with(LocalDensity.current) { FOLLOW_THRESHOLD.toPx() }
    var follow by remember { mutableStateOf(true) }

    // Only re-evaluate "follow" when a gesture settles: intermediate values
    // include our own programmatic scroll and must not disable following.
    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.value to scrollState.isScrollInProgress }
            .collect { (value, scrolling) ->
                if (!scrolling) {
                    follow = value >= scrollState.maxValue - followThreshold
                }
            }
    }

    // Text growth changes maxValue after layout; stay pinned if following.
    LaunchedEffect(scrollState.maxValue) {
        if (follow && !scrollState.isScrollInProgress) {
            scrollState.scrollTo(scrollState.maxValue)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (transcript.isBlank()) {
            Text(
                text = stringResource(R.string.transcript_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState),
                contentAlignment = Alignment.TopCenter,
            ) {
                Text(
                    text = transcript,
                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp),
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                )
            }
        }

        JumpToLatest(
            visible = !follow,
            onClick = {
                follow = true
                scope.launch { scrollState.animateScrollTo(scrollState.maxValue) }
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp),
        )
    }
}

@Composable
private fun JumpToLatest(visible: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.85f),
        exit = fadeOut() + scaleOut(targetScale = 0.85f),
        modifier = modifier,
    ) {
        FilledTonalButton(onClick = onClick) {
            Icon(
                imageVector = LucideIcons.chevronDown,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.transcript_jump_latest))
        }
    }
}

@Preview(showBackground = true, heightDp = 640)
@Composable
private fun LiveTranscriptPagePreview() {
    SpeakrTheme {
        LiveTranscriptPageContent(
            transcript = "This is what the full live transcript looks like while you are recording. " +
                "New words keep arriving and the page follows along until you scroll up to read " +
                "something you missed.",
            status = TranscriptStatus(recording = true, paused = false, elapsed = 83),
            onBack = {},
        )
    }
}
