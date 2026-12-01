package dev.kalebjs.speakr.recorder.data

/**
 * In-process send arbitration: exactly one sender may own a path at a time.
 *
 * Prevents the recorder finalize's `UploadWorker.kick()` from racing the
 * drawer's inline `submit()` and uploading the same file twice. This is process
 * state, not persistence, so it deliberately does not belong to the queue.
 */
class SendArbiter {

    /** Paths with an upload attempt in flight (inline submit or worker). */
    private val inFlight = mutableSetOf<String>()

    /**
     * Armed by the drawer just before ACTION_STOP when the user chose
     * "Finish & send": the finalize path must skip its own kick so the
     * drawer's submit remains the only sender.
     */
    @Volatile
    var sendArmed: Boolean = false

    @Synchronized
    fun claim(path: String): Boolean =
        if (path in inFlight) false else {
            inFlight.add(path)
            true
        }

    @Synchronized
    fun release(path: String) {
        inFlight.remove(path)
    }
}
