package dev.kalebjs.speakr.recorder.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.util.Locale

/**
 * The structured answer the model is asked for. [rawText] is set when a model
 * ignored the JSON contract (common with small local models): showing its prose
 * is friendlier than turning a usable answer into an error.
 */
data class MeetingSummary(
    val summary: String = "",
    val keyPoints: List<String> = emptyList(),
    val decisions: List<String> = emptyList(),
    val actionItems: List<String> = emptyList(),
    val catchUp: List<String> = emptyList(),
    val currentTopic: String = "",
    val rawText: String? = null,
) {
    val hasContent: Boolean
        get() = !rawText.isNullOrBlank() ||
            summary.isNotBlank() ||
            keyPoints.isNotEmpty() ||
            decisions.isNotEmpty() ||
            actionItems.isNotEmpty() ||
            catchUp.isNotEmpty() ||
            currentTopic.isNotBlank()
}

internal const val SUMMARY_SYSTEM_PROMPT = """
You are a meeting assistant embedded in a voice recorder. You receive a live transcript of a meeting that is still in progress.
Return exactly one JSON object and nothing else. Do not wrap it in a markdown code fence.

Schema:
{
  "summary": "3-6 sentence overview of the meeting so far",
  "key_points": ["the most important points discussed"],
  "decisions": ["a decision that has already been made"],
  "action_items": ["a task or follow-up, with an owner when one was named"],
  "catch_up": ["the minimum someone who missed the meeting needs to know, most important first"],
  "current_topic": "one sentence describing what is being discussed right now"
}

Rules:
- Use only the transcript. Never invent facts, names, numbers, or owners.
- If a section has nothing, use an empty array (or an empty string for current_topic).
- Keep each bullet under 25 words. Write in the transcript's language.
- "current_topic" must reflect the most recent part of the transcript.
- Ignore small talk and filler unless it matters for the meeting.
"""

/**
 * Chat models have different context windows; a 48k-character transcript would
 * overflow many local ones. The recent tail is what matters for "current
 * topic" and catching up, so keep the opening for context plus the latest text.
 */
internal const val MAX_TRANSCRIPT_CHARS = 24_000
internal const val HEAD_TRANSCRIPT_CHARS = 4_000

internal fun fitTranscript(transcript: String): String {
    val text = transcript.trim()
    if (text.length <= MAX_TRANSCRIPT_CHARS) return text
    val head = text.take(HEAD_TRANSCRIPT_CHARS)
    val tail = text.takeLast(MAX_TRANSCRIPT_CHARS - HEAD_TRANSCRIPT_CHARS)
    val omitted = text.length - head.length - tail.length
    return "$head\n\n[... $omitted characters of earlier transcript omitted ...]\n\n$tail"
}

internal fun buildSummaryPrompt(transcript: String, elapsedSeconds: Long): String = buildString {
    append("Meeting in progress. Elapsed: ")
    append(formatPromptClock(elapsedSeconds))
    append(".\n\nTranscript so far:\n\n")
    append(fitTranscript(transcript))
}

private fun formatPromptClock(seconds: Long): String {
    val h = seconds / SECONDS_PER_HOUR
    val m = (seconds % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
    val s = seconds % SECONDS_PER_MINUTE
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3_600L

private val summaryJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

/**
 * Parse a model reply into [MeetingSummary]. Tolerates fenced JSON, leading
 * prose, a bare string where an array was requested, and complete refusal to
 * follow the schema (the text is kept verbatim).
 */
fun parseSummaryResponse(text: String): MeetingSummary {
    val trimmed = text.trim()
    val structured = if (trimmed.isEmpty()) {
        null
    } else {
        extractJsonObject(trimmed)?.let { candidate ->
            runCatching { summaryJson.parseToJsonElement(candidate).jsonObject }.getOrNull()
        }?.let { obj ->
            MeetingSummary(
                summary = obj.stringValue("summary"),
                keyPoints = obj.stringList("key_points"),
                decisions = obj.stringList("decisions"),
                actionItems = obj.stringList("action_items"),
                catchUp = obj.stringList("catch_up"),
                currentTopic = obj.stringValue("current_topic"),
            )
        }
    }
    return structured?.takeIf { it.hasContent }
        ?: MeetingSummary(rawText = trimmed.takeIf { it.isNotEmpty() })
}

private fun extractJsonObject(text: String): String? {
    val start = text.indexOf('{')
    val end = text.lastIndexOf('}')
    return if (start >= 0 && end > start) text.substring(start, end + 1) else null
}

private fun JsonObject.stringValue(key: String): String {
    val element = this[key]
    return if (element == null || element is JsonNull) {
        ""
    } else {
        (element as? JsonPrimitive)?.content?.trim().orEmpty()
    }
}

private fun JsonObject.stringList(key: String): List<String> = when (val element = this[key]) {
    null -> emptyList()
    is JsonNull -> emptyList()
    is JsonArray -> element.mapNotNull { item ->
        if (item is JsonNull) {
            null
        } else {
            (item as? JsonPrimitive)?.content?.trim()?.takeIf { it.isNotEmpty() }
        }
    }
    is JsonPrimitive -> listOfNotNull(element.content.trim().takeIf { it.isNotEmpty() })
    else -> emptyList()
}
