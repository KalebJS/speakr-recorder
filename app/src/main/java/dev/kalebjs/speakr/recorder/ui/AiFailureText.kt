package dev.kalebjs.speakr.recorder.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kalebjs.speakr.recorder.R
import dev.kalebjs.speakr.recorder.ai.AiFailure
import dev.kalebjs.speakr.recorder.ai.AiFailureKind

/** Localized headline for a provider failure; details are shown separately. */
@Composable
internal fun aiFailureMessage(failure: AiFailure): String = when (failure.kind) {
    AiFailureKind.NOT_CONFIGURED -> stringResource(R.string.ai_error_not_configured)
    AiFailureKind.UNAUTHORIZED -> stringResource(R.string.ai_error_unauthorized)
    AiFailureKind.RATE_LIMITED -> stringResource(R.string.ai_error_rate_limited)
    AiFailureKind.HTTP -> stringResource(R.string.ai_error_http, failure.code ?: 0)
    AiFailureKind.NETWORK -> stringResource(R.string.ai_error_network)
    AiFailureKind.MALFORMED -> stringResource(R.string.ai_error_malformed)
    AiFailureKind.EMPTY_TRANSCRIPT -> stringResource(R.string.ai_error_empty)
    AiFailureKind.UNKNOWN -> stringResource(R.string.ai_error_unknown)
}

/** Error container shared by the AI tab and the setup screen's test result. */
@Composable
internal fun AiFailureCard(failure: AiFailure, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = aiFailureMessage(failure),
                style = MaterialTheme.typography.bodyMedium,
            )
            val detail = failure.detail
            if (!detail.isNullOrBlank()) {
                Text(
                    text = stringResource(R.string.ai_error_detail, detail),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
