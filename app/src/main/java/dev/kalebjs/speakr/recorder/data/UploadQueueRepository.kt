package dev.kalebjs.speakr.recorder.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Observable, crash-safe upload queue.
 *
 * The in-memory list is the source of truth for readers; every mutation is
 * serialized by a mutex, persisted atomically through [UploadQueueFile], and
 * published to [entries]. Loading happens lazily inside the same mutex, so a
 * mutation that races process start can never overwrite the stored queue with
 * an empty in-memory list.
 */
class UploadQueueRepository(
    private val file: UploadQueueFile,
    private val scope: CoroutineScope,
) {

    private val mutex = Mutex()
    private var loaded = false

    private val _entries = MutableStateFlow<List<PendingUpload>>(emptyList())
    val entries: StateFlow<List<PendingUpload>> = _entries.asStateFlow()

    /** Kick off the initial load without blocking Application.onCreate. */
    fun start() {
        scope.launch { ensureLoaded() }
    }

    suspend fun ensureLoaded() {
        mutex.withLock { loadLocked() }
    }

    suspend fun snapshot(): List<PendingUpload> {
        ensureLoaded()
        return _entries.value
    }

    /** Apply [block] to a copy, persist it, then publish the new list. */
    suspend fun mutate(block: (MutableList<PendingUpload>) -> Unit): List<PendingUpload> =
        mutex.withLock {
            loadLocked()
            val items = _entries.value.toMutableList()
            block(items)
            // Publish only after the write succeeds: a failed save must not
            // make the UI claim entries that are not on disk.
            file.save(items)
            _entries.value = items.toList()
            items
        }

    /** Add [entry] unless its path is already queued. */
    suspend fun enqueue(entry: PendingUpload) = mutate { items ->
        if (items.none { it.path == entry.path }) items.add(entry)
    }

    suspend fun update(entry: PendingUpload) = mutate { items ->
        val index = items.indexOfFirst { it.path == entry.path }
        if (index >= 0) items[index] = entry
    }

    suspend fun remove(path: String) = mutate { items ->
        items.removeAll { it.path == path }
    }

    private fun loadLocked() {
        if (loaded) return
        _entries.value = file.load()
        loaded = true
    }
}
