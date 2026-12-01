package dev.kalebjs.speakr.recorder

import dev.kalebjs.speakr.recorder.upload.BackoffPolicy
import dev.kalebjs.speakr.recorder.upload.QueueTransition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Drains the upload queue in the background. Failed uploads stay queued and
 * are retried with capped exponential backoff whenever the app or a finished
 * recording kicks the worker. Entries marked wifiOnly are held until the
 * active network is unmetered (network callback wakes the worker).
 */
object UploadWorker {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = AtomicBoolean(false)
    private val rerun = AtomicBoolean(false)

    /**
     * Serialized drain with a rerun flag: a kick that arrives mid-drain is
     * replayed instead of being silently dropped. Called from the UI thread,
     * the capture thread, the connectivity callback, and service finalize.
     */
    fun kick() {
        if (!running.compareAndSet(false, true)) {
            rerun.set(true)
            return
        }
        scope.launch {
            try {
                do {
                    rerun.set(false)
                    drain()
                } while (rerun.get())
            } finally {
                running.set(false)
                // Close the race between the loop check and clearing the flag.
                if (rerun.get()) kick()
            }
        }
    }

    private suspend fun drain() {
        if (!App.isConfigured) return
        val api = SpeakrApi(App.serverUrl, App.apiToken)
        val queue = App.loadQueue()
        val now = System.currentTimeMillis()

        for (item in queue) {
            val file = File(item.path)
            if (!file.exists()) {
                App.removeQueued(item.path)
                continue
            }
            // Abandoned entries never auto-retry; an explicit send revives them.
            if (item.abandoned) continue
            if (item.attempts > 0) {
                if (now - item.lastAttemptAt < BackoffPolicy.delayFor(item.attempts)) continue
            }
            // Metered-network gate: hold wifiOnly entries until Wi-Fi.
            if (item.wifiOnly && NetworkMonitor.isMetered(App.context)) continue
            // Held for review: only an explicit send (drawer/queue screen)
            // releases it. A failed inline attempt (attempts > 0) re-enters
            // the normal retry path.
            if (item.holdForReview && item.attempts == 0) continue

            // One sender at a time: skip if the inline submit already owns
            // this file (or vice versa). Prevents double uploads.
            if (!App.claimSend(item.path)) continue
            try {
                api.upload(file, item.tagIds)
                App.removeQueued(item.path)
                file.delete()
                App.toast("Sent to Speakr")
            } catch (e: Exception) {
                val updated = QueueTransition.afterFailure(item, now)
                // Always persist the attempt. Persisting only the retry case was
                // the bug: the terminal entry stayed at attempts = 9, so it was
                // retried forever, re-alerted, and copied to Downloads each pass.
                App.updateQueueEntry(updated)
                if (updated.abandoned) {
                    val savedName = App.saveRecordingToDownloads(item.path)
                    App.uploadFailure.postValue(
                        if (savedName != null) {
                            "Upload failed after ${BackoffPolicy.MAX_ATTEMPTS} attempts — a copy is saved in Downloads as \"$savedName\"."
                        } else {
                            "Upload failed after ${BackoffPolicy.MAX_ATTEMPTS} attempts — kept on device"
                        }
                    )
                }
                // Server unreachable: stop hammering, retry on next kick
                if (e.message?.contains("Server error 5", ignoreCase = true) == true ||
                    e.message?.contains("timeout", ignoreCase = true) == true ||
                    e.message?.contains("Unable to resolve", ignoreCase = true) == true ||
                    e.message?.contains("Failed to connect", ignoreCase = true) == true
                ) break
            } finally {
                App.releaseSend(item.path)
            }
        }
    }
}