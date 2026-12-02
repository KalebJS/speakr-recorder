package dev.kalebjs.speakr.recorder.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kalebjs.speakr.recorder.R
import dev.kalebjs.speakr.recorder.ai.AiFailure
import dev.kalebjs.speakr.recorder.ai.MeetingSummary

/** Scrollable result: summary, bullets, catch-up notes, then current topic. */
@Composable
internal fun SummaryBody(
    summary: MeetingSummary,
    failure: AiFailure?,
    loading: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        if (failure != null) {
            AiFailureCard(failure)
            TextButton(onClick = onRetry) { Text(stringResource(R.string.ai_retry)) }
        }
        if (loading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        val raw = summary.rawText
        if (!raw.isNullOrBlank()) {
            // A model that ignored the JSON contract still produced something
            // useful; show its prose instead of an error.
            Text(
                text = raw,
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp),
            )
        } else {
            if (summary.summary.isNotBlank()) {
                SummarySection(R.string.ai_summary) {
                    Text(
                        text = summary.summary,
                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp),
                    )
                }
            }
            BulletSection(R.string.ai_key_points, summary.keyPoints)
            BulletSection(R.string.ai_decisions, summary.decisions)
            BulletSection(R.string.ai_action_items, summary.actionItems)
            BulletSection(
                R.string.ai_catch_up,
                summary.catchUp,
                subtitle = stringResource(R.string.ai_catch_up_subtitle),
            )
            if (summary.currentTopic.isNotBlank()) {
                CurrentTopicCard(summary.currentTopic)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SummarySection(@StringRes title: Int, subtitle: String? = null, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        content()
    }
}

@Composable
private fun BulletSection(@StringRes title: Int, items: List<String>, subtitle: String? = null) {
    if (items.isEmpty()) return
    SummarySection(title, subtitle) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (item in items) {
                Row {
                    Box(
                        modifier = Modifier
                            .padding(top = 9.dp)
                            .size(5.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = item,
                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun CurrentTopicCard(topic: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.ai_current_topic),
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                text = topic,
                style = MaterialTheme.typography.titleMedium.copy(lineHeight = 24.sp),
            )
        }
    }
}
