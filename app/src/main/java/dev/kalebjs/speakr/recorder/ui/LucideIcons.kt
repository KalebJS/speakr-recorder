package dev.kalebjs.speakr.recorder.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private const val ICON_SIZE_DP = 24
private const val VIEWPORT_SIZE = 24f
private const val STROKE_WIDTH = 2f

/**
 * The Lucide icons this app uses, embedded as [ImageVector]s so the full
 * 1,600-icon pack is not bundled. Paths are from https://lucide.dev
 * (ISC License), drawn on a 24x24 grid with 2dp rounded strokes.
 */
internal object LucideIcons {
    val arrowLeft: ImageVector by lazy {
        icon("ArrowLeft", "m12 19-7-7 7-7", "M19 12H5")
    }

    val settings: ImageVector by lazy {
        icon(
            "Settings",
            "M9.671 4.136a2.34 2.34 0 0 1 4.659 0 2.34 2.34 0 0 0 3.319 1.915 2.34 2.34 0 0 1 2.33 " +
                "4.033 2.34 2.34 0 0 0 0 3.831 2.34 2.34 0 0 1-2.33 4.033 2.34 2.34 0 0 0-3.319 " +
                "1.915 2.34 2.34 0 0 1-4.659 0 2.34 2.34 0 0 0-3.32-1.915 2.34 2.34 0 0 1-2.33-4.033 " +
                "2.34 2.34 0 0 0 0-3.831A2.34 2.34 0 0 1 6.35 6.051a2.34 2.34 0 0 0 3.319-1.915",
            "M15 12a3 3 0 1 1-6 0 3 3 0 1 1 6 0",
        )
    }

    val check: ImageVector by lazy {
        icon("Check", "M20 6 9 17l-5-5")
    }

    val x: ImageVector by lazy {
        icon("X", "M18 6 6 18", "m6 6 12 12")
    }

    val moreHorizontal: ImageVector by lazy {
        icon("MoreHorizontal", "M5 12h.01", "M12 12h.01", "M19 12h.01")
    }

    val chevronUp: ImageVector by lazy {
        icon("ChevronUp", "m18 15-6-6-6 6")
    }

    val chevronDown: ImageVector by lazy {
        icon("ChevronDown", "m6 9 6 6 6-6")
    }

    val refresh: ImageVector by lazy {
        icon(
            "RefreshCw",
            "M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8",
            "M21 3v5h-5",
            "M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16",
            "M8 16H3v5",
        )
    }

    val timer: ImageVector by lazy {
        icon(
            "Timer",
            "M10 2h4",
            "m12 14 3-3",
            "M12 6a8 8 0 1 0 0 16 8 8 0 0 0 0-16",
        )
    }

    val trash: ImageVector by lazy {
        icon(
            "Trash2",
            "M3 6h18",
            "M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6",
            "M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2",
            "M10 11v6",
            "M14 11v6",
        )
    }

    private fun icon(name: String, vararg paths: String): ImageVector {
        val builder = ImageVector.Builder(
            name = name,
            defaultWidth = ICON_SIZE_DP.dp,
            defaultHeight = ICON_SIZE_DP.dp,
            viewportWidth = VIEWPORT_SIZE,
            viewportHeight = VIEWPORT_SIZE,
        )
        for (path in paths) {
            builder.addPath(
                pathData = addPathNodes(path),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = STROKE_WIDTH,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return builder.build()
    }
}
