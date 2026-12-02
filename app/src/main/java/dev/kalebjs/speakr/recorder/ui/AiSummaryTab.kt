package dev.kalebjs.speakr.recorder.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kalebjs.speakr.recorder.App
import dev.kalebjs.speakr.recorder.R
import dev.kalebjs.speakr.recorder.ai.AiFailure
import dev.kalebjs.speakr.recorder.ai.AiProvider
import dev.kalebjs.speakr.recorder.ai.AiSummaryPhase
import dev.kalebjs.speakr.recorder.ai.AiSummaryState
import kotlinx.coroutines.delay

/**
 * The AI tab of the live transcript. The first visit in a session summarizes
 * once; afterwards only the refresh button sends the transcript again, and the
 * toolbar keeps saying when the last answer arrived.
 */
@Composable
internal fun AiSummaryTab(
    sessionPath: String?,
    transcript: String,
    provider: AiProvider?,
    model: String,
    modifier: Modifier = Modifier,
) {
    val state by App.ai.state.collectAsStateWithLifecycle()
    val current = if (state.sessionPath == sessionPath) state else AiSummaryState(sessionPath = sessionPath)
    val loading = current.phase == AiSummaryPhase.LOADING
    val canRefresh = sessionPath != null && transcript.isNotBlank() && !loading
    val providerName = provider?.displayName ?: stringResource(R.string.ai_provider_off)
    val destination = if (model.isBlank()) {
        stringResource(R.string.ai_sent_to_provider, providerName)
    } else {
        stringResource(R.string.ai_sent_to, providerName, model)
    }

    AutoSummarizeOnce(sessionPath = sessionPath, phase = current.phase, transcript = transcript)

    val onRefresh: () -> Unit = {
        sessionPath?.let { path ->
            App.ai.refresh(path, transcript, App.recorder.state.value.elapsedSeconds)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        AiToolbar(
            destination = destination,
            updatedAtMillis = current.updatedAtMillis,
            loading = loading,
            canRefresh = canRefresh,
            onRefresh = onRefresh,
        )
        SummaryPane(
            state = current,
            hasTranscript = transcript.isNotBlank(),
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Fires exactly once per session: the phase guard turns later visits into no-ops. */
@Composable
private fun AutoSummarizeOnce(sessionPath: String?, phase: AiSummaryPhase, transcript: String) {
    // Keyed on isNotBlank, not the whole transcript: the auto-run must fire when
    // the first words arrive, then stay quiet as the live text keeps growing.
    LaunchedEffect(sessionPath, phase, transcript.isNotBlank()) {
        if (sessionPath != null && transcript.isNotBlank() && phase == AiSummaryPhase.IDLE) {
            App.ai.autoSummarize(sessionPath, transcript, App.recorder.state.value.elapsedSeconds)
        }
    }
}

@Composable
private fun SummaryPane(state: AiSummaryState, hasTranscript: Boolean, onRefresh: () -> Unit, modifier: Modifier) {
    val summary = state.summary
    val failure = state.failure
    when {
        state.phase == AiSummaryPhase.LOADING && summary == null -> LoadingState(modifier)
        summary == null && failure != null -> FailureState(failure, onRetry = onRefresh, modifier = modifier)
        summary == null -> EmptyState(hasTranscript = hasTranscript, modifier = modifier)
        else -> SummaryBody(
            summary = summary,
            failure = failure,
            loading = state.phase == AiSummaryPhase.LOADING,
            onRetry = onRefresh,
            modifier = modifier,
        )
    }
}

@Composable
private fun AiToolbar(
    destination: String,
    updatedAtMillis: Long?,
    loading: Boolean,
    canRefresh: Boolean,
    onRefresh: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(top = 12.dp, bottom = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = destination,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (updatedAtMillis != null) {
                    UpdatedAgo(updatedAtMillis)
                }
            }
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
            } else {
                IconButton(onClick = onRefresh, enabled = canRefresh) {
                    Icon(
                        imageVector = LucideIcons.refresh,
                        contentDescription = stringResource(R.string.ai_refresh),
                    )
                }
            }
        }
        if (loading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        }
    }
}

@Composable
private fun UpdatedAgo(updatedAtMillis: Long) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(updatedAtMillis) {
        while (true) {
            now = System.currentTimeMillis()
            delay(UPDATED_TICK_MS)
        }
    }
    val delta = (now - updatedAtMillis).coerceAtLeast(0)
    val label = when {
        delta < MINUTE_MS -> stringResource(R.string.ai_updated_just_now)
        delta < HOUR_MS -> stringResource(R.string.ai_updated_minutes, (delta / MINUTE_MS).toInt())
        delta < DAY_MS -> stringResource(R.string.ai_updated_hours, (delta / HOUR_MS).toInt())
        else -> stringResource(R.string.ai_updated_days, (delta / DAY_MS).toInt())
    }
    Text(
        text = label,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun LoadingState(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(24.dp),
        ) {
            CircularProgressIndicator()
            Text(
                text = stringResource(R.string.ai_summarizing),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun EmptyState(hasTranscript: Boolean, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(
                if (hasTranscript) R.string.ai_empty else R.string.ai_empty_listening,
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(24.dp),
        )
    }
}

@Composable
private fun FailureState(failure: AiFailure, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(24.dp),
        ) {
            AiFailureCard(failure)
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.ai_retry))
            }
        }
    }
}

private const val UPDATED_TICK_MS = 15_000L
private const val MINUTE_MS = 60_000L
private const val HOUR_MS = 3_600_000L
private const val DAY_MS = 86_400_000L
