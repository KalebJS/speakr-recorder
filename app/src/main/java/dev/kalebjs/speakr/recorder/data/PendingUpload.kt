package dev.kalebjs.speakr.recorder.data

import kotlinx.serialization.Serializable

@Serializable
data class PendingUpload(
    val path: String,
    val tagIds: List<Long>,
    val attempts: Int = 0,
    val lastAttemptAt: Long = 0,
    /** Wait for an unmetered network before this upload is allowed to run. */
    val wifiOnly: Boolean = false,
    /** Parked for user review (standalone stop) — never auto-uploaded. */
    val holdForReview: Boolean = false,
    /** Retry budget exhausted — only an explicit send may revive it. */
    val abandoned: Boolean = false,
)
