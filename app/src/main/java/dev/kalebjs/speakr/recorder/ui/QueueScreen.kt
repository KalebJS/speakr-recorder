package dev.kalebjs.speakr.recorder.ui

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kalebjs.speakr.recorder.App
import dev.kalebjs.speakr.recorder.MainViewModel
import dev.kalebjs.speakr.recorder.R
import dev.kalebjs.speakr.recorder.data.PendingUpload
import java.io.File

@Composable
internal fun QueueScreen(vm: MainViewModel, onMetered: Boolean, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val items by App.queue.entries.collectAsStateWithLifecycle()

    Surface(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        Log.i(BACK_DEBUG_TAG, "queue-back clicked")
                        onBack()
                    },
                    modifier = Modifier
                        .systemGestureExclusion()
                        .logBackPointerEvents("queue-back"),
                ) {
                    Icon(
                        imageVector = LucideIcons.arrowLeft,
                        contentDescription = stringResource(R.string.action_back),
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    stringResource(
                        if (onMetered) R.string.queue_on_mobile else R.string.queue_on_wifi,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                stringResource(R.string.queue_title),
                style = MaterialTheme.typography.headlineSmall,
            )
            if (items.isEmpty()) {
                Spacer(Modifier.height(32.dp))
                Text(
                    stringResource(R.string.queue_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                items.forEach { item ->
                    QueueItemCard(
                        item = item,
                        onMetered = onMetered,
                        onSendNow = { vm.sendFromQueue(item.path) },
                        onDelete = { vm.discard(item.path) },
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueItemCard(item: PendingUpload, onMetered: Boolean, onSendNow: () -> Unit, onDelete: () -> Unit) {
    val file = remember(item.path) { File(item.path) }
    val size = remember(item.path) { formatSizeMb(if (file.exists()) file.length() else 0L) }
    val status = when {
        item.abandoned -> stringResource(R.string.queue_status_abandoned)
        item.wifiOnly && onMetered -> stringResource(R.string.queue_status_waiting_wifi)
        item.attempts > 0 -> stringResource(R.string.queue_status_retrying, item.attempts)
        item.holdForReview -> stringResource(R.string.queue_status_review)
        else -> stringResource(R.string.queue_status_queued)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(16.dp),
    ) {
        Text(
            file.name,
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            stringResource(R.string.queue_item_meta, status, size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onSendNow) {
                Text(stringResource(R.string.action_send_now))
            }
            OutlinedButton(onClick = onDelete) {
                Text(
                    stringResource(R.string.action_delete),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun QueueItemCardPreview() {
    SpeakrTheme {
        Column(modifier = Modifier.padding(16.dp)) {
            QueueItemCard(
                item = PendingUpload(
                    path = "/tmp/speakr-20261201-120000.m4a",
                    tagIds = emptyList(),
                    attempts = 2,
                ),
                onMetered = true,
                onSendNow = {},
                onDelete = {},
            )
        }
    }
}
