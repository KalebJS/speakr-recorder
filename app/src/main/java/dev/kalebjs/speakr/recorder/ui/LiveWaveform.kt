package dev.kalebjs.speakr.recorder.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.kalebjs.speakr.recorder.App
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.math.sqrt

/**
 * Live level history for the waveform. Collects the (fast-changing) level here
 * rather than in [RecordScreen] so audio samples only invalidate this canvas,
 * not the timer, caption, button, and update banner around it.
 */
@Composable
internal fun LiveWaveform(active: Boolean, pendingPath: String?, modifier: Modifier = Modifier) {
    val levels = remember { mutableStateListOf<Float>() }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        App.recorder.state
            .map { it.level }
            .distinctUntilChanged()
            .collect { lvl ->
                // Perceptual boost: sqrt makes quiet speech visible.
                val norm = sqrt(lvl.coerceIn(0.0, 1.0)).coerceAtLeast(0.06)
                levels.add(norm.toFloat())
                while (levels.size > BARS) levels.removeAt(0)
            }
    }
    // Clear bars when the recording is fully consumed (sent/discarded). When
    // paused the session still exists, so the bars stay put.
    LaunchedEffect(active, pendingPath) {
        if (!active && pendingPath == null) levels.clear()
    }
    Waveform(levels = levels, active = active, modifier = modifier)
}

@Composable
private fun Waveform(levels: List<Float>, active: Boolean, modifier: Modifier = Modifier) {
    val barColor = if (active) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp),
    ) {
        val n = BARS
        val gap = 3.dp.toPx()
        val barW = (size.width - gap * (n - 1)) / n
        if (!active && levels.isEmpty()) {
            val cy = size.height / 2
            repeat(n) { i ->
                val x = i * (barW + gap)
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, cy - 1.dp.toPx()),
                    size = Size(barW, 2.dp.toPx()),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
            }
        } else {
            val start = (n - levels.size).coerceAtLeast(0)
            levels.forEachIndexed { i, v ->
                val slot = start + i
                val x = slot * (barW + gap)
                val h = (size.height * v).coerceAtLeast(6.dp.toPx())
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, (size.height - h) / 2),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(barW / 2),
                )
            }
        }
    }
}

private const val BARS = 48

@Preview(showBackground = true)
@Composable
private fun LiveWaveformPreview() {
    SpeakrTheme {
        Waveform(
            levels = listOf(0.12f, 0.3f, 0.55f, 0.82f, 0.44f, 0.68f, 0.97f, 0.5f),
            active = true,
            modifier = Modifier.padding(vertical = 24.dp),
        )
    }
}
