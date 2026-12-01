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
import dev.kalebjs.speakr.recorder.App
import dev.kalebjs.speakr.recorder.MainViewModel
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
internal fun QueueScreen(vm: MainViewModel, onMetered: Boolean, onBack: () -> Unit) {
    val items by App.queue.entries.collectAsStateWithLifecycle()

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onBack) { Text("← Back") }
                Spacer(Modifier.weight(1f))
                Text(
                    if (onMetered) "On mobile data" else "On Wi-Fi",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                "Upload queue",
                style = MaterialTheme.typography.headlineSmall
            )
            if (items.isEmpty()) {
                Spacer(Modifier.height(32.dp))
                Text(
                    "Nothing queued — recordings appear here until they're sent.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                items.forEach { item ->
                    QueueItemCard(
                        item = item,
                        onMetered = onMetered,
                        onSendNow = { vm.sendFromQueue(item.path) },
                        onDelete = { vm.discard(item.path) }
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueItemCard(
    item: PendingUpload,
    onMetered: Boolean,
    onSendNow: () -> Unit,
    onDelete: () -> Unit
) {
    val file = remember(item.path) { File(item.path) }
    val sizeMb = if (file.exists()) file.length() / (1024.0 * 1024.0) else 0.0
    val status = when {
        item.abandoned -> "Failed — copy saved to Downloads"
        item.wifiOnly && onMetered -> "Waiting for Wi-Fi"
        item.attempts > 0 -> "Failed ${item.attempts}× — will retry"
        item.holdForReview -> "Ready to review"
        else -> "Queued"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(16.dp)
    ) {
        Text(
            file.name,
            style = MaterialTheme.typography.bodyLarge
        )
        Spacer(Modifier.height(2.dp))
        Text(
            "$status · %.1f MB".format(sizeMb),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onSendNow) {
                Text("Send now")
            }
            OutlinedButton(onClick = onDelete) {
                Text("Delete", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
