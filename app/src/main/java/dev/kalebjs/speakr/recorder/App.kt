package dev.kalebjs.speakr.recorder

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import dev.kalebjs.speakr.recorder.data.PendingUpload
import dev.kalebjs.speakr.recorder.data.SendArbiter
import dev.kalebjs.speakr.recorder.data.SettingsRepository
import dev.kalebjs.speakr.recorder.data.Tag
import dev.kalebjs.speakr.recorder.data.UploadQueueFile
import dev.kalebjs.speakr.recorder.data.UploadQueueRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** Process-wide singleton state bus between UI, service, and queue. */
object App {
    lateinit var context: Context
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var settings: SettingsRepository
        private set

    lateinit var queue: UploadQueueRepository
        private set

    /** Exactly one sender may own a path at a time; see [SendArbiter]. */
    val sendArbiter = SendArbiter()

    val recording = MutableLiveData(false)
    val paused = MutableLiveData(false)
    private val _elapsed = MutableLiveData(0L)
    val elapsed: LiveData<Long> = _elapsed
    private val _level = MutableLiveData(0.0)
    val level: LiveData<Double> = _level
    private val _transcript = MutableLiveData("")
    val transcript: LiveData<String> = _transcript
    val recordingFilePath = MutableLiveData<String?>(null)
    /**
     * Authoritative send target for the current session. [recordingFilePath]
     * is only the UI mirror: it is posted from background threads, and every
     * upload/queue path clears it once its own file is consumed — guarded so a
     * stale send can never wipe the path of a recording that started since.
     */
    private val sessionPath = SessionPath()

    val lastMessage = MutableLiveData<String?>(null)
    val successFlash = MutableLiveData(false)
    /** Failsafe alert: shown once when an upload permanently fails. */
    val uploadFailure = MutableLiveData<String?>(null)
    val tags = MutableLiveData<List<Tag>>(emptyList())
    /** Non-null while the "mobile data" send prompt is on screen. */
    val sendPrompt = MutableLiveData<String?>(null)
    /** One-shot: the microphone permission is permanently denied. */
    val micPermissionBlocked = MutableLiveData(false)

    private val json = Json { ignoreUnknownKeys = true }

    private var initialized = false

    /** Idempotent: Application.onCreate and tests/tools may both call this. */
    @Synchronized
    fun init(app: Application) {
        if (initialized) return
        initialized = true
        context = app
        settings = SettingsRepository(app)
        queue = UploadQueueRepository(
            UploadQueueFile(File(app.filesDir, "upload_queue.json"), json),
            appScope
        )
        queue.start()
        loadTagsCache()
        // Registered exactly once per process, not on every activity creation.
        NetworkMonitor.watchUnmetered(app) {
            UploadWorker.kick()
        }
    }

    private val tagsCacheFile: File
        get() = File(context.filesDir, "tags_cache.json")

    @Synchronized
    fun loadTagsCache(): List<Tag> {
        val cached = if (tagsCacheFile.exists()) {
            try {
                json.decodeFromString<List<Tag>>(tagsCacheFile.readText())
            } catch (_: Exception) {
                emptyList()
            }
        } else emptyList()
        if (tags.value == null || tags.value!!.isEmpty()) tags.postValue(cached)
        return cached
    }

    @Synchronized
    fun saveTagsCache(tags: List<Tag>) {
        tagsCacheFile.writeText(json.encodeToString(tags))
        this.tags.postValue(tags)
    }

    fun toast(msg: String) = lastMessage.postValue(msg)

    fun onTick(seconds: Long) = _elapsed.postValue(seconds)

    fun resetClock() {
        _elapsed.postValue(0)
    }

    fun onLevel(rms: Double) = _level.postValue(rms)

    /** Rolling live-transcription text (finals + current partial) from the service. */
    fun onTranscription(text: String) = _transcript.postValue(text)

    /**
     * Failsafe: copy a recording into the public Downloads folder (MediaStore,
     * no storage permission needed on API 29+). Returns the display name.
     */
    fun saveRecordingToDownloads(path: String): String? {
        return try {
            val src = File(path)
            if (!src.exists()) return null
            val resolver = context.contentResolver
            var name = src.name
            // Avoid silent collisions: if the name already exists in Downloads,
            // prefix with a timestamp instead of letting the system rename it.
            val existing = resolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                "${MediaStore.MediaColumns.DISPLAY_NAME} = ?",
                arrayOf(name),
                null
            )?.use { it.count > 0 } == true
            if (existing) {
                val dot = name.lastIndexOf('.')
                name = if (dot > 0) {
                    "speakr-${System.currentTimeMillis()}" + name.substring(dot)
                } else {
                    "speakr-${System.currentTimeMillis()}.m4a"
                }
            }
            val cv = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "audio/mp4")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
                ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                src.inputStream().use { it.copyTo(out) }
            }
            val done = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(uri, done, null, null)
            name
        } catch (_: Exception) {
            null
        }
    }

    /** The recording awaiting tags/send right now, if any (source of truth). */
    fun currentSessionPath(): String? = sessionPath.value

    /** Point the session at [path], or null once it has been consumed. */
    fun setSessionPath(path: String?) {
        sessionPath.set(path)
        recordingFilePath.postValue(path)
    }

    /**
     * Clear the send target — but only if it still points at [path]. Pass null
     * to force-clear when the owning session is aborting or finalizing.
     *
     * Without the guard, a slow/failed send of an old recording clears the
     * path of whatever recording is live by then, which greys out
     * "Finish & send to Speakr" for a session whose audio is still safe.
     */
    fun clearSessionPath(path: String? = null) {
        if (sessionPath.clear(path)) recordingFilePath.postValue(null)
    }

    fun onRecordingStarted(path: String) {
        setSessionPath(path)
        recording.postValue(true)
    }
}