package dev.kalebjs.speakr.recorder.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeetingSummaryTest {

    @Test
    fun `parses the requested schema`() {
        val json = """
            {
              "summary": "The team agreed to ship on Friday.",
              "key_points": ["Release is Friday"],
              "decisions": ["Freeze code on Thursday"],
              "action_items": ["Bob updates the changelog"],
              "catch_up": ["We are shipping Friday"],
              "current_topic": "The release checklist"
            }
        """.trimIndent()

        val summary = parseSummaryResponse(json)

        assertEquals("The team agreed to ship on Friday.", summary.summary)
        assertEquals(listOf("Release is Friday"), summary.keyPoints)
        assertEquals(listOf("Freeze code on Thursday"), summary.decisions)
        assertEquals(listOf("Bob updates the changelog"), summary.actionItems)
        assertEquals(listOf("We are shipping Friday"), summary.catchUp)
        assertEquals("The release checklist", summary.currentTopic)
        assertNull(summary.rawText)
        assertTrue(summary.hasContent)
    }

    @Test
    fun `strips a markdown fence and surrounding prose`() {
        val text = "Here you go:\n```json\n{\"summary\":\"Ship it\",\"current_topic\":\"Launch\"}\n```\nThanks"

        val summary = parseSummaryResponse(text)

        assertEquals("Ship it", summary.summary)
        assertEquals("Launch", summary.currentTopic)
    }

    @Test
    fun `accepts a string where a list was requested`() {
        val summary = parseSummaryResponse("""{"summary":"x","key_points":"one point"}""")

        assertEquals(listOf("one point"), summary.keyPoints)
    }

    @Test
    fun `falls back to raw text when the model ignores json`() {
        val summary = parseSummaryResponse("We talked about the launch and agreed to ship on Friday.")

        assertEquals("We talked about the launch and agreed to ship on Friday.", summary.rawText)
        assertTrue(summary.hasContent)
    }

    @Test
    fun `unknown json keys fall back to raw text`() {
        val summary = parseSummaryResponse("""{"answer":"not the schema"}""")

        assertNotNull(summary.rawText)
        assertTrue(summary.hasContent)
    }

    @Test
    fun `blank responses have no content`() {
        assertFalse(parseSummaryResponse("   ").hasContent)
        assertFalse(parseSummaryResponse("").hasContent)
    }

    @Test
    fun `long transcripts keep the start and the end`() {
        val text = "START" + "a".repeat(30_000) + "END"

        val fitted = fitTranscript(text)

        assertTrue(fitted.startsWith("START"))
        assertTrue(fitted.endsWith("END"))
        assertTrue(fitted.contains("characters of earlier transcript omitted"))
        assertTrue(fitted.length < text.length)
    }

    @Test
    fun `short transcripts are unchanged`() {
        assertEquals("hello", fitTranscript("  hello  "))
    }

    @Test
    fun `prompt says the meeting is live and includes the transcript`() {
        val prompt = buildSummaryPrompt("Alice: ship Friday", 62)

        assertTrue(prompt.startsWith("Meeting in progress. Elapsed: 01:02."))
        assertTrue(prompt.contains("Alice: ship Friday"))
    }

    @Test
    fun `prompt clock handles hours`() {
        assertTrue(buildSummaryPrompt("x", 3_661).startsWith("Meeting in progress. Elapsed: 1:01:01."))
    }
}
