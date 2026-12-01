package dev.kalebjs.speakr.recorder.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class TranscriptAssemblerTest {

    @Test
    fun `a new utterance does not erase the previous transcript`() {
        val assembler = TranscriptAssembler()
        assembler.startSession()
        assembler.onPartial("batch one says hello there")
        assembler.beginUtterance()
        assembler.onPartial("batch two says more words now")

        assertEquals(
            "batch one says hello there batch two says more words now",
            assembler.toString(),
        )
    }

    @Test
    fun `partials within an utterance replace each other`() {
        val assembler = TranscriptAssembler()
        assembler.startSession()
        assembler.onPartial("the quick")
        assembler.onPartial("the quick brown fox")
        assembler.onPartial("the quick brown fox jumps")

        assertEquals("the quick brown fox jumps", assembler.toString())
    }

    @Test
    fun `a fresh partial at a missed boundary keeps the previous utterance`() {
        val assembler = TranscriptAssembler()
        assembler.startSession()
        assembler.onPartial("batch one says hello")
        assembler.onPartial("batch two says goodbye")

        assertEquals("batch one says hello batch two says goodbye", assembler.toString())
    }

    @Test
    fun `revised words in the active utterance do not split it`() {
        val assembler = TranscriptAssembler()
        assembler.startSession()
        assembler.onPartial("the quick brown fox jump")
        assembler.onPartial("the quick brown fox jumps over")

        assertEquals("the quick brown fox jumps over", assembler.toString())
    }

    @Test
    fun `an empty final keeps the active partial`() {
        val assembler = TranscriptAssembler()
        assembler.startSession()
        assembler.onPartial("hello there")
        assembler.onFinal("")

        assertEquals("hello there", assembler.toString())
    }

    @Test
    fun `a final for the current utterance is appended once`() {
        val assembler = TranscriptAssembler()
        assembler.startSession()
        assembler.onPartial("batch one")
        assembler.beginUtterance()
        assembler.onPartial("batch two")
        assembler.onFinal("batch two")

        assertEquals("batch one batch two", assembler.toString())
    }

    @Test
    fun `a final covering the session replaces committed utterances`() {
        val assembler = TranscriptAssembler()
        assembler.startSession()
        assembler.onPartial("batch one")
        assembler.beginUtterance()
        assembler.onPartial("batch two")
        assembler.onFinal("batch one batch two final")

        assertEquals("batch one batch two final", assembler.toString())
    }

    @Test
    fun `ending a session keeps the active partial for the next session`() {
        val assembler = TranscriptAssembler()
        assembler.startSession()
        assembler.onPartial("first session")
        assembler.endSession()
        assembler.startSession()
        assembler.onPartial("second session")

        assertEquals("first session second session", assembler.toString())
    }

    @Test
    fun `reset clears everything`() {
        val assembler = TranscriptAssembler()
        assembler.startSession()
        assembler.onPartial("old words")
        assembler.reset()
        assembler.startSession()
        assembler.onPartial("new words")

        assertEquals("new words", assembler.toString())
    }
}
