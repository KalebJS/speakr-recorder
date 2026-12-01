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
internal fun SubmissionDrawer(
    recording: Boolean,
    paused: Boolean,
    uploading: Boolean,
    path: String?,
    tags: List<Tag>,
    elapsed: Long,
    onSubmit: (List<Long>) -> Unit,
    onDiscard: () -> Unit,
    onDismiss: () -> Unit
) {
    val selected = remember { mutableStateListOf<Long>() }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (recording && !paused) {
                Box(
                    Modifier
                        .size(10.dp)
                        .background(MaterialTheme.colorScheme.error, CircleShape)
                )
                Spacer(Modifier.width(10.dp))
            }
            Text(
                when {
                    recording && !paused -> "Recording… ${formatElapsed(elapsed)}"
                    recording && paused -> "Paused — ${formatElapsed(elapsed)}"
                    else -> "Ready to send"
                },
                style = MaterialTheme.typography.titleMedium
            )
        }

        Text(
            when {
                recording && !paused -> "Recording continues in the background. Pause or stop it to enable sending."
                recording && paused -> "Recording is paused. Sending will finish the session and upload."
                uploading -> "Uploading…"
                else -> "Pick one or more tags (optional), then send to your Speakr."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        TagChipRow(
            tags = tags,
            selected = selected,
            onToggle = { tag ->
                if (selected.contains(tag.id)) selected.remove(tag.id) else selected.add(tag.id)
            }
        )

        Button(
            onClick = { onSubmit(selected.toList()) },
            enabled = path != null && !uploading && (!recording || paused),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            if (uploading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(Modifier.width(12.dp))
                Text("Uploading…")
            } else {
                Text(
                    when {
                        recording && !paused -> "Stop recording to send"
                        recording && paused -> "Finish & send to Speakr"
                        else -> "Send to Speakr"
                    }
                )
            }
        }
        OutlinedButton(
            onClick = onDiscard,
            enabled = path != null && !uploading && (!recording || paused),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text("Discard recording", color = MaterialTheme.colorScheme.error)
        }
    }
}

/** Flowing chip layout — wraps naturally, no ragged fixed rows. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagChipRow(
    tags: List<Tag>,
    selected: MutableList<Long>,
    onToggle: (Tag) -> Unit
) {
    if (tags.isEmpty()) {
        Text(
            "No tags available — they sync when your server is reachable. You can still send without a tag.",
            style = MaterialTheme.typography.bodySmall
        )
        return
    }
    androidx.compose.foundation.layout.FlowRow {
        tags.forEach { tag ->
            val isSel = selected.contains(tag.id)
            val bg = if (isSel) parseTagColor(tag.color) ?: MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surfaceVariant
            val fg = if (isSel) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
            Box(
                modifier = Modifier
                    .padding(end = 8.dp, bottom = 8.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(bg)
                    .clickable { onToggle(tag) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(tag.name, color = fg, fontSize = 14.sp)
            }
        }
    }
}

private fun parseTagColor(hex: String?): Color? {
    if (hex == null || !hex.startsWith("#") || hex.length < 7) return null
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        null
    }
}

