package dev.kalebjs.speakr.recorder

import android.annotation.SuppressLint
import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import dev.kalebjs.speakr.recorder.ai.AiSummaryController
import dev.kalebjs.speakr.recorder.ai.aiConfig
import dev.kalebjs.speakr.recorder.audio.RecorderController
import dev.kalebjs.speakr.recorder.data.SendArbiter
import dev.kalebjs.speakr.recorder.data.SettingsRepository
import dev.kalebjs.speakr.recorder.data.Tag
import dev.kalebjs.speakr.recorder.data.UploadQueueFile
import dev.kalebjs.speakr.recorder.data.UploadQueueRepository
import dev.kalebjs.speakr.recorder.net.NetworkMonitor
import dev.kalebjs.speakr.recorder.upload.UploadWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Process-wide wiring: application context, repositories, and the recording
 * controller. UI state lives in StateFlows owned by those objects; one-shot
 * messages go through [dev.kalebjs.speakr.recorder.ui.UiEvents].
 */
@SuppressLint("StaticFieldLeak") // Application context lives for the process by design.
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

    /** Recording state shared by the service, transcriber, and UI. */
    val recorder = RecorderController()

    /**
     * Live AI summary state for the transcript's AI tab. Created lazily so the
     * config lambda can read [settings] after [init] has run; the lambda itself
     * is only evaluated when a summary is requested.
     */
    val ai: AiSummaryController by lazy {
        AiSummaryController(
            scope = appScope,
            config = { settings.current.aiConfig() },
        )
    }

    private val _tags = MutableStateFlow<List<Tag>>(emptyList())
    val tags: StateFlow<List<Tag>> = _tags.asStateFlow()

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
            appScope,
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
        } else {
            emptyList()
        }
        if (_tags.value.isEmpty()) _tags.value = cached
        return cached
    }

    @Synchronized
    fun saveTagsCache(tags: List<Tag>) {
        tagsCacheFile.writeText(json.encodeToString(tags))
        _tags.value = tags
    }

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
                null,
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
}
