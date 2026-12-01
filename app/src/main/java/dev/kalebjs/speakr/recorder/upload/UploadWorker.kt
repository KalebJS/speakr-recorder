package dev.kalebjs.speakr.recorder.upload
import dev.kalebjs.speakr.recorder.App
import dev.kalebjs.speakr.recorder.net.NetworkMonitor
import dev.kalebjs.speakr.recorder.net.SpeakrApi
import dev.kalebjs.speakr.recorder.net.SpeakrException
import dev.kalebjs.speakr.recorder.net.isUnrecoverable
import dev.kalebjs.speakr.recorder.ui.UiEvent
import dev.kalebjs.speakr.recorder.ui.UiEvents

import dev.kalebjs.speakr.recorder.data.PendingUpload
import dev.kalebjs.speakr.recorder.upload.BackoffPolicy
import dev.kalebjs.speakr.recorder.upload.KickGate
import dev.kalebjs.speakr.recorder.upload.QueuePolicy
import dev.kalebjs.speakr.recorder.upload.QueueTransition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/**
 * Drains the upload queue in the background. Failed uploads stay queued and
 * are retried with capped exponential backoff whenever the app or a finished
 * recording kicks the worker. Entries marked wifiOnly are held until the
 * active network is unmetered (network callback wakes the worker).
 */
object UploadWorker {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Serialized drain: a kick that arrives mid-drain is replayed instead of
     * being silently dropped. Called from the UI thread, the capture thread,
     * the connectivity callback, and service finalize.
     */
    private val kicks = KickGate(scope) { drain() }

    fun kick() = kicks.kick()

    private suspend fun drain() {
        if (!App.settings.isConfigured) return
        val settings = App.settings.current
        val api = SpeakrApi(settings.serverUrl, settings.apiToken)
        val queue = App.queue.snapshot()
        val now = System.currentTimeMillis()
        val metered = NetworkMonitor.isMetered(App.context)

        for (item in queue) {
            val file = File(item.path)
            if (!file.exists()) {
                App.queue.remove(item.path)
                continue
            }
            // Abandoned, backoff, Wi-Fi-only, and review-only gates.
            if (!QueuePolicy.canAttempt(item, now, metered)) continue

            // One sender at a time: skip if the inline submit already owns
            // this file (or vice versa). Prevents double uploads.
            if (!App.sendArbiter.claim(item.path)) continue
            try {
                api.upload(file, item.tagIds)
                App.queue.remove(item.path)
                file.delete()
                UiEvents.emit(UiEvent.Toast("Sent to Speakr"))
            } catch (e: SpeakrException) {
                val updated = QueueTransition.afterFailure(item, now)
                // Always persist the attempt. Persisting only the retry case was
                // the bug: the terminal entry stayed at attempts = 9, so it was
                // retried forever, re-alerted, and copied to Downloads each pass.
                App.queue.update(updated)
                if (updated.abandoned) {
                    val savedName = App.saveRecordingToDownloads(item.path)
                    UiEvents.emit(
                        UiEvent.UploadFailed(
                            if (savedName != null) {
                                "Upload failed after ${BackoffPolicy.MAX_ATTEMPTS} attempts — a copy is saved in Downloads as \"$savedName\"."
                            } else {
                                "Upload failed after ${BackoffPolicy.MAX_ATTEMPTS} attempts — kept on device"
                            }
                        )
                    )
                }
                // 401 needs a new token; 5xx/transport failures mean the server
                // is unreachable right now. Stop the drain and retry on the
                // next kick instead of hammering every entry in the queue.
                if (e is SpeakrException.Unauthorized) {
                    UiEvents.emit(
                        UiEvent.UploadFailed("Upload rejected — check your API token in Settings")
                    )
                }
                if (e.isUnrecoverable) break
            } catch (e: Exception) {
                // Unexpected local failure: record the attempt and keep going.
                App.queue.update(QueueTransition.afterFailure(item, now))
            } finally {
                App.sendArbiter.release(item.path)
            }
        }
    }
}