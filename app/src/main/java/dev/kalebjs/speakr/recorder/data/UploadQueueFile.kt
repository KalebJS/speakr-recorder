package dev.kalebjs.speakr.recorder.data

import dev.kalebjs.speakr.recorder.PendingUpload
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

/**
 * Crash-safe storage for the upload queue.
 *
 * Writes go to a temporary file in the same directory, are fsynced, then
 * renamed over the target. Rename is atomic on Android, so a crash leaves
 * either the old queue or the new one — never a truncated JSON file.
 */
class UploadQueueFile(
    private val file: File,
    private val json: Json,
) {

    @Synchronized
    fun load(): MutableList<PendingUpload> {
        if (!file.exists()) return mutableListOf()
        return try {
            json.decodeFromString<List<PendingUpload>>(file.readText()).toMutableList()
        } catch (_: Exception) {
            // A torn write must never erase the queue silently. Quarantine the
            // bad file (kept for recovery) instead of overwriting it with [].
            quarantine()
            mutableListOf()
        }
    }

    @Synchronized
    fun save(items: List<PendingUpload>) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        FileOutputStream(tmp).use { out ->
            out.write(json.encodeToString(items).toByteArray())
            out.flush()
            out.fd.sync()
        }
        if (!tmp.renameTo(file)) {
            // Same-directory rename is atomic on Android. The fallback only
            // covers filesystems that refuse to replace an existing target.
            file.delete()
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    private fun quarantine() {
        val corrupt = File(file.parentFile, file.name + ".corrupt")
        corrupt.delete()
        if (!file.renameTo(corrupt)) {
            try {
                file.copyTo(corrupt, overwrite = true)
                file.delete()
            } catch (_: Exception) {
                // Leave it in place; the next load will retry.
            }
        }
    }
}
