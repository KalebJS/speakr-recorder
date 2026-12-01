package dev.kalebjs.speakr.recorder.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun LiveWaveform(
    levels: List<Float>,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val barColor = if (active) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.surfaceVariant
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
    ) {
        val n = 48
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
                    cornerRadius = CornerRadius(2.dp.toPx())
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
                    cornerRadius = CornerRadius(barW / 2)
                )
            }
        }
    }
}

