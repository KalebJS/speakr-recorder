package dev.kalebjs.speakr.recorder.audio

/** Snapshot of everything the recording UI needs to render. */
data class RecordingState(
    val recording: Boolean = false,
    val paused: Boolean = false,
    val elapsedSeconds: Long = 0,
    val level: Double = 0.0,
    val transcript: String = "",
    val pendingPath: String? = null,
)
