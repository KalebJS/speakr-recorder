package dev.kalebjs.speakr.recorder.upload

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Serializes [action] with a rerun flag. A kick that arrives while the action
 * is running is replayed once after it finishes; further kicks during the same
 * run are conflated. Safe to call from any thread.
 */
internal class KickGate(
    private val scope: CoroutineScope,
    private val action: suspend () -> Unit,
) {

    private val running = AtomicBoolean(false)
    private val rerun = AtomicBoolean(false)

    fun kick() {
        if (!running.compareAndSet(false, true)) {
            rerun.set(true)
            return
        }
        scope.launch {
            try {
                do {
                    rerun.set(false)
                    action()
                } while (rerun.get())
            } finally {
                running.set(false)
                // Close the race between the loop check and clearing the flag.
                if (rerun.get()) kick()
            }
        }
    }
}
