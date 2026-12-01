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

@Composable
internal fun RecordButton(recording: Boolean, paused: Boolean, onClick: () -> Unit) {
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
    Box(
        modifier = Modifier
            .size(size.dp)
            .semantics {
                contentDescription = when {
                    recording && !paused -> "Pause recording"
                    paused -> "Resume recording"
                    else -> "Start recording"
                }
            }
            .background(color, CircleShape)
            .border(4.dp, MaterialTheme.colorScheme.surfaceVariant, CircleShape)
            .clickable(onClick = onClick),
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
