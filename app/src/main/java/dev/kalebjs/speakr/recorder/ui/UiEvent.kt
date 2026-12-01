package dev.kalebjs.speakr.recorder.ui

/**
 * One-shot user-facing occurrences. State that merely has a latest value
 * belongs in a StateFlow; these are things where every occurrence matters and
 * the old `MutableLiveData.postValue` silently coalesced them.
 */
sealed interface UiEvent {
    data class Toast(val message: String) : UiEvent
    data object Sent : UiEvent
    data class UploadFailed(val message: String) : UiEvent
    data class SendPrompt(val path: String) : UiEvent
    data object UpdateInstalled : UiEvent
    data object MicPermissionBlocked : UiEvent
}
