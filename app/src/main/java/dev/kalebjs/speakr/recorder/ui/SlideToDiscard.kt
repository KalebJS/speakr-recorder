package dev.kalebjs.speakr.recorder.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.kalebjs.speakr.recorder.R
import kotlin.math.roundToInt

/** Fraction of the track the handle must cross before the discard commits. */
internal const val DISCARD_COMMIT_FRACTION = 0.8f

private const val DISABLED_ALPHA = 0.38f
private const val LABEL_FADE_FACTOR = 1.8f

/**
 * Position-only commit: a fast but short fling must not delete a recording.
 * A zero-width (not yet measured) track can never commit.
 */
internal fun shouldDiscard(offsetPx: Float, maxOffsetPx: Float): Boolean =
    maxOffsetPx > 0f && offsetPx / maxOffsetPx >= DISCARD_COMMIT_FRACTION

/**
 * Destructive action that requires a deliberate horizontal drag instead of a
 * tap, so a stray thumb cannot delete a recording. The handle springs back
 * until it crosses [DISCARD_COMMIT_FRACTION]; TalkBack gets an equivalent
 * click action so the gesture is not the only way to discard.
 */
@Composable
internal fun SlideToDiscard(enabled: Boolean, onDiscard: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.drawer_slide_to_discard)
    val action = stringResource(R.string.drawer_discard)
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    val thumbSize = 44.dp
    val trackHeight = 52.dp
    val inset = 4.dp
    val thumbSizePx = with(density) { thumbSize.toPx() }
    val insetPx = with(density) { inset.toPx() }

    var trackWidthPx by remember { mutableFloatStateOf(0f) }
    val targetPx = remember { mutableFloatStateOf(0f) }
    val dragging = remember { mutableStateOf(false) }
    val maxOffsetPx = (trackWidthPx - thumbSizePx - insetPx * 2f).coerceAtLeast(0f)

    // Track the finger 1:1 while dragging, then spring back (or settle at the
    // end on commit) once the gesture is released.
    val offsetPx by rememberDiscardOffset(targetPx.floatValue, dragging.value)

    // A disable mid-gesture (upload starts, recording resumes) must not leave
    // the handle parked part-way.
    LaunchedEffect(enabled) {
        if (!enabled) {
            dragging.value = false
            targetPx.floatValue = 0f
        }
    }

    val progress = if (maxOffsetPx > 0f) (offsetPx / maxOffsetPx).coerceIn(0f, 1f) else 0f
    val labelAlpha = (1f - progress * LABEL_FADE_FACTOR).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .discardTrack(
                enabled = enabled,
                trackHeight = trackHeight,
                trackColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.3f),
                onWidthChange = { trackWidthPx = it.width.toFloat() },
            )
            .discardDrag(
                enabled = enabled,
                maxOffsetPx = maxOffsetPx,
                targetPx = targetPx,
                onDraggingChange = { dragging.value = it },
                onCommit = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDiscard()
                },
            )
            .discardSemantics(enabled = enabled, action = action, onDiscard = onDiscard),
        contentAlignment = Alignment.CenterStart,
    ) {
        DiscardTrackContent(
            label = label,
            labelAlpha = labelAlpha,
            offsetPx = offsetPx,
            thumbSize = thumbSize,
            inset = inset,
        )
    }
}

/** Track styling; [trackHeight] is the pill's full height. */
private fun Modifier.discardTrack(
    enabled: Boolean,
    trackHeight: Dp,
    trackColor: Color,
    borderColor: Color,
    onWidthChange: (IntSize) -> Unit,
): Modifier = this
    .fillMaxWidth()
    .height(trackHeight)
    .alpha(if (enabled) 1f else DISABLED_ALPHA)
    .clip(RoundedCornerShape(trackHeight / 2))
    .background(trackColor)
    .border(width = 1.dp, color = borderColor, shape = RoundedCornerShape(trackHeight / 2))
    .onSizeChanged(onWidthChange)

/** Snap to the finger while dragging; animate the settle when released. */
@Composable
private fun rememberDiscardOffset(targetPx: Float, dragging: Boolean): State<Float> = animateFloatAsState(
    targetValue = targetPx,
    animationSpec = if (dragging) {
        snap()
    } else {
        spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
    },
    label = "discard handle offset",
)

/**
 * Drag-to-commit gesture; the track only settles at either end. [targetPx] is
 * read live in the release callback so the final delta cannot be missed by a
 * frame that has not recomposed yet.
 */
@Composable
private fun Modifier.discardDrag(
    enabled: Boolean,
    maxOffsetPx: Float,
    targetPx: MutableFloatState,
    onDraggingChange: (Boolean) -> Unit,
    onCommit: () -> Unit,
): Modifier = draggable(
    state = rememberDraggableState { delta ->
        targetPx.floatValue = (targetPx.floatValue + delta).coerceIn(0f, maxOffsetPx)
    },
    orientation = Orientation.Horizontal,
    enabled = enabled,
    onDragStarted = { onDraggingChange(true) },
    onDragStopped = { _ ->
        onDraggingChange(false)
        if (shouldDiscard(targetPx.floatValue, maxOffsetPx)) {
            targetPx.floatValue = maxOffsetPx
            onCommit()
        } else {
            targetPx.floatValue = 0f
        }
    },
)

/** TalkBack cannot slide, so expose the same action as a click. */
private fun Modifier.discardSemantics(enabled: Boolean, action: String, onDiscard: () -> Unit): Modifier =
    semantics(mergeDescendants = true) {
        contentDescription = action
        if (enabled) {
            onClick(label = action) {
                onDiscard()
                true
            }
        } else {
            disabled()
        }
    }

@Composable
private fun BoxScope.DiscardTrackContent(label: String, labelAlpha: Float, offsetPx: Float, thumbSize: Dp, inset: Dp) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier
            .align(Alignment.Center)
            .alpha(labelAlpha),
    )
    Box(
        modifier = Modifier
            .padding(inset)
            .offset { IntOffset(offsetPx.roundToInt(), 0) }
            .size(thumbSize)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.error),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = LucideIcons.trash,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onError,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SlideToDiscardPreview() {
    SpeakrTheme {
        SlideToDiscard(
            enabled = true,
            onDiscard = {},
            modifier = Modifier.padding(16.dp),
        )
    }
}
