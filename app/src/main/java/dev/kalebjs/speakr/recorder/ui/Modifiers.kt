package dev.kalebjs.speakr.recorder.ui

import android.util.Log
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput

/** Logcat tag for taps that ripple but never click. */
internal const val BACK_DEBUG_TAG = "SpeakrBack"

/**
 * Consumes every pointer event so taps cannot reach the content below.
 * `clickable(enabled = false)` registers no pointer handling at all.
 */
fun Modifier.blockTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            event.changes.forEach { it.consume() }
        }
    }
}

/**
 * Temporary diagnostics for the back button. Logs the press and release this
 * target sees before (Initial) and after (Final) the rest of the tree handles
 * them, including whether anything consumed the event. A release that is
 * already consumed on the Initial pass means the system or a parent cancelled
 * the touch before the button could click.
 */
fun Modifier.logBackPointerEvents(label: String): Modifier = this
    .pointerInput(label, PointerEventPass.Initial) {
        logPointerEvents(label, PointerEventPass.Initial)
    }
    .pointerInput(label, PointerEventPass.Final) {
        logPointerEvents(label, PointerEventPass.Final)
    }

private suspend fun PointerInputScope.logPointerEvents(label: String, pass: PointerEventPass) {
    var downAt = 0L
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(pass)
            val change = event.changes.firstOrNull() ?: continue
            when (event.type) {
                PointerEventType.Press -> {
                    downAt = System.currentTimeMillis()
                    Log.i(
                        BACK_DEBUG_TAG,
                        "$label/$pass press at ${change.position} consumed=${change.isConsumed}",
                    )
                }
                PointerEventType.Release -> {
                    val held = if (downAt == 0L) "?" else "${System.currentTimeMillis() - downAt}ms"
                    Log.i(
                        BACK_DEBUG_TAG,
                        "$label/$pass release after $held consumed=${change.isConsumed}",
                    )
                    downAt = 0L
                }
            }
        }
    }
}
