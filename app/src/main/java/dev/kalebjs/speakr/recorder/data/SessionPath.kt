package dev.kalebjs.speakr.recorder.data

/**
 * Guarded holder for "the recording that is currently awaiting send".
 *
 * Upload bookkeeping runs on background threads and finishes minutes after the
 * fact: a successful or failed send of file A must never clear the send target
 * of file B, which by then may be the live recording. Clearing therefore names
 * the path it intends to clear and is a no-op when the session moved on.
 */
class SessionPath {

    @Volatile
    var value: String? = null
        private set

    /** Point the session at [path] — a new recording, or null when consumed. */
    @Synchronized
    fun set(path: String?) {
        value = path
    }

    /**
     * Clear only when the session still points at [expected]. A null
     * [expected] force-clears (the owning session is aborting/finalizing).
     *
     * @return true when the holder was actually cleared.
     */
    @Synchronized
    fun clear(expected: String? = null): Boolean {
        if (expected != null && value != expected) return false
        value = null
        return true
    }
}
