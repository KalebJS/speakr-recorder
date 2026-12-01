package dev.kalebjs.speakr.recorder.audio

/** A shared prefix of at least 1/3 of the shorter text is a revision, not a new utterance. */
private const val SAME_UTTERANCE_PREFIX_RATIO = 3

/**
 * Append-only assembly of live transcript text across recognizer sessions and
 * utterances.
 *
 * A recognizer session can span several utterances: it replaces partial
 * results with a fresh hypothesis at each new utterance, so the previous
 * utterance must be committed first. Sessions can also end without a final
 * result, so the active hypothesis must survive the next session. Finals may
 * cover the whole session or only the utterance that just ended; the former
 * replaces this session's committed text instead of duplicating it.
 *
 * Not thread-safe; call from the main thread like the recognizer callbacks.
 */
internal class TranscriptAssembler {

    /** Committed text from earlier sessions and utterances. */
    private val committed = StringBuilder()

    /** Latest partial of the active utterance. */
    private val current = StringBuilder()

    /** [committed] length when the active recognizer session began. */
    private var sessionBase = 0

    fun reset() {
        committed.setLength(0)
        current.setLength(0)
        sessionBase = 0
    }

    /** A recognizer session is starting; keep text from prior sessions. */
    fun startSession() {
        commitCurrent()
        sessionBase = committed.length
    }

    /** The recognizer started a new utterance; the previous one is complete. */
    fun beginUtterance() {
        commitCurrent()
    }

    /** Latest partial for the active utterance; may revise earlier words. */
    fun onPartial(text: String) {
        val next = text.trim()
        if (next.isEmpty()) return
        if (current.isNotEmpty() && !isSameUtterance(current.toString(), next)) {
            // Some recognizers do not report the boundary; a completely new
            // hypothesis still means the previous utterance is done.
            commitCurrent()
        }
        current.setLength(0)
        current.append(next)
    }

    /**
     * Final result for the session. A non-empty final supersedes the active
     * partial; if it covers this session's already-committed utterances, it
     * replaces them instead of being appended after them.
     */
    fun onFinal(text: String) {
        val finalText = text.trim()
        if (finalText.isEmpty()) {
            commitCurrent()
            return
        }
        val committedThisSession = committed.substring(sessionBase).trim()
        if (committedThisSession.isNotEmpty() && finalText.startsWith(committedThisSession)) {
            committed.setLength(sessionBase)
        }
        current.setLength(0)
        append(finalText)
    }

    /** The session ended without a final; keep what it last showed. */
    fun endSession() {
        commitCurrent()
    }

    override fun toString(): String {
        val sb = StringBuilder(committed)
        if (sb.isNotEmpty() && current.isNotEmpty()) sb.append(' ')
        sb.append(current)
        return sb.toString()
    }

    private fun commitCurrent() {
        val text = current.toString().trim()
        current.setLength(0)
        if (text.isNotEmpty()) append(text)
    }

    private fun append(text: String) {
        if (committed.isNotEmpty()) committed.append(' ')
        committed.append(text)
    }

    private fun isSameUtterance(previous: String, next: String): Boolean {
        val shorter = minOf(previous.length, next.length)
        var common = 0
        while (common < shorter && previous[common].equals(next[common], ignoreCase = true)) common++
        return previous.startsWith(next) ||
            next.startsWith(previous) ||
            common * SAME_UTTERANCE_PREFIX_RATIO >= shorter
    }
}
