package dev.kalebjs.speakr.recorder.upload

import dev.kalebjs.speakr.recorder.data.PendingUpload

/**
 * Pure eligibility rules for an automatic queue attempt. File existence and
 * send arbitration are handled by the worker; everything here is a state
 * decision that can be unit-tested.
 */
object QueuePolicy {

    fun canAttempt(item: PendingUpload, now: Long, metered: Boolean): Boolean {
        if (item.abandoned) return false
        if (item.attempts > 0 &&
            now - item.lastAttemptAt < BackoffPolicy.delayFor(item.attempts)
        ) {
            return false
        }
        if (item.wifiOnly && metered) return false
        if (item.holdForReview && item.attempts == 0) return false
        return true
    }
}
