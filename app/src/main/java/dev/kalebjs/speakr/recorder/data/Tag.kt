package dev.kalebjs.speakr.recorder.data

import kotlinx.serialization.Serializable

@Serializable
data class Tag(val id: Long, val name: String, val color: String? = null)
