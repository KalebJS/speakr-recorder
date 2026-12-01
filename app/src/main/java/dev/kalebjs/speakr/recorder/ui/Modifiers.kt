package dev.kalebjs.speakr.recorder.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Consumes every pointer event so taps cannot reach the content below.
 * `clickable(enabled = false)` registers no pointer handling at all.
 *
 * Do not put this on a container with clickable children. Compose's click
 * detector checks consumption on the Final pass for every event that is not a
 * clean down/up pair; these consumptions then look like a cancellation, so the
 * child shows a ripple but never fires its click.
 */
fun Modifier.blockTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            event.changes.forEach { it.consume() }
        }
    }
}
