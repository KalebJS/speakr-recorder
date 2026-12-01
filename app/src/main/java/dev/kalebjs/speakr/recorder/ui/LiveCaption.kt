package dev.kalebjs.speakr.recorder.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kalebjs.speakr.recorder.update.SelfUpdate
import dev.kalebjs.speakr.recorder.update.UpdateInfo
import dev.kalebjs.speakr.recorder.update.UpdatePhase
import dev.kalebjs.speakr.recorder.data.PendingUpload
import dev.kalebjs.speakr.recorder.data.Tag
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import java.io.File
import kotlin.math.sqrt

private const val LIVE_CAPTION_WORDS = 14

/**
 * Live transcription caption between the waveform and the record button: the
 * newest ~14 words of the rolling transcript, newest at full opacity and older
 * words progressively faded (1.0 → 0.55 → 0.3 → 0.16), like a live caption.
 * Collapses to nothing when idle or when transcription is unavailable.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LiveCaption(transcript: String, visible: Boolean) {
    val words = remember(transcript) {
        transcript.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    }
    AnimatedVisibility(
        visible = visible && words.isNotEmpty(),
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            val start = (words.size - LIVE_CAPTION_WORDS).coerceAtLeast(0)
            val color = MaterialTheme.colorScheme.onSurfaceVariant
            val style = MaterialTheme.typography.bodyLarge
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
                        .padding(horizontal = 3.dp)
                )
            }
        }
    }
}

