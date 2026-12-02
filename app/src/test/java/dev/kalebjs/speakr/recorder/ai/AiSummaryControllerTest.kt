package dev.kalebjs.speakr.recorder.ai

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiSummaryControllerTest {

    private val config = AiConfig(
        provider = AiProvider.OPENAI,
        apiKey = "sk-test",
        model = "gpt-4.1",
        baseUrl = "https://api.openai.com/v1",
    )

    @Test
    fun `first auto run summarizes once and later auto runs are ignored`() = runTest {
        var calls = 0
        val controller = AiSummaryController(
            scope = this,
            config = { config },
            summarizer = AiSummarizer { _, _, _ ->
                calls++
                MeetingSummary(summary = "Ship Friday")
            },
            now = { 1_000L },
        )

        controller.autoSummarize("path-a", "hello", 10)
        advanceUntilIdle()

        assertEquals(1, calls)
        assertEquals(AiSummaryPhase.READY, controller.state.value.phase)
        assertEquals("Ship Friday", controller.state.value.summary?.summary)
        assertEquals(1_000L, controller.state.value.updatedAtMillis)

        controller.autoSummarize("path-a", "hello, more words", 20)
        advanceUntilIdle()

        assertEquals(1, calls)
    }

    @Test
    fun `auto does nothing without words or configuration`() = runTest {
        var calls = 0
        val noConfig = AiSummaryController(
            scope = this,
            config = { null },
            summarizer = AiSummarizer { _, _, _ ->
                calls++
                MeetingSummary(summary = "x")
            },
        )
        noConfig.autoSummarize("p", "text", 0)
        advanceUntilIdle()
        assertEquals(0, calls)
        assertEquals(AiSummaryPhase.IDLE, noConfig.state.value.phase)

        val controller = AiSummaryController(
            scope = this,
            config = { config },
            summarizer = AiSummarizer { _, _, _ ->
                calls++
                MeetingSummary(summary = "x")
            },
        )
        controller.autoSummarize("p", "   ", 0)
        advanceUntilIdle()
        assertEquals(0, calls)
        assertEquals(AiSummaryPhase.IDLE, controller.state.value.phase)
    }

    @Test
    fun `a failure stays until the user refreshes`() = runTest {
        var calls = 0
        var fail = true
        val controller = AiSummaryController(
            scope = this,
            config = { config },
            summarizer = AiSummarizer { _, _, _ ->
                calls++
                if (fail) throw AiException.Unauthorized()
                MeetingSummary(summary = "recovered")
            },
        )

        controller.autoSummarize("p", "text", 0)
        advanceUntilIdle()
        assertEquals(AiSummaryPhase.ERROR, controller.state.value.phase)
        assertEquals(AiFailureKind.UNAUTHORIZED, controller.state.value.failure?.kind)

        // Re-opening the tab must not hammer the provider after a failed auto-run.
        controller.autoSummarize("p", "text", 0)
        advanceUntilIdle()
        assertEquals(1, calls)

        fail = false
        controller.refresh("p", "text", 0)
        advanceUntilIdle()
        assertEquals(2, calls)
        assertEquals(AiSummaryPhase.READY, controller.state.value.phase)
        assertNull(controller.state.value.failure)
    }

    @Test
    fun `refresh is ignored while a request is in flight`() = runTest {
        val gate = CompletableDeferred<MeetingSummary>()
        var calls = 0
        val controller = AiSummaryController(
            scope = this,
            config = { config },
            summarizer = AiSummarizer { _, _, _ ->
                calls++
                gate.await()
            },
        )

        controller.refresh("p", "text", 0)
        runCurrent()
        controller.refresh("p", "text", 0)
        runCurrent()

        assertEquals(1, calls)
        assertEquals(AiSummaryPhase.LOADING, controller.state.value.phase)

        gate.complete(MeetingSummary(summary = "done"))
        advanceUntilIdle()

        assertEquals(AiSummaryPhase.READY, controller.state.value.phase)
        assertEquals("done", controller.state.value.summary?.summary)
    }

    @Test
    fun `refresh keeps the previous answer visible while loading`() = runTest {
        val gate = CompletableDeferred<MeetingSummary>()
        var calls = 0
        val controller = AiSummaryController(
            scope = this,
            config = { config },
            summarizer = AiSummarizer { _, _, _ ->
                calls++
                if (calls == 1) MeetingSummary(summary = "first") else gate.await()
            },
        )

        controller.refresh("p", "text", 0)
        advanceUntilIdle()
        assertEquals("first", controller.state.value.summary?.summary)

        controller.refresh("p", "text", 0)
        assertEquals(AiSummaryPhase.LOADING, controller.state.value.phase)
        assertEquals("first", controller.state.value.summary?.summary)

        gate.complete(MeetingSummary(summary = "second"))
        advanceUntilIdle()
        assertEquals("second", controller.state.value.summary?.summary)
    }

    @Test
    fun `a new session supersedes an in-flight request`() = runTest {
        val first = CompletableDeferred<MeetingSummary>()
        val second = CompletableDeferred<MeetingSummary>()
        var calls = 0
        val controller = AiSummaryController(
            scope = this,
            config = { config },
            summarizer = AiSummarizer { _, _, elapsed ->
                calls++
                if (elapsed == 1L) first.await() else second.await()
            },
        )

        controller.refresh("path-a", "one", 1)
        runCurrent()
        controller.refresh("path-b", "two", 2)
        runCurrent()
        assertEquals(2, calls)

        first.complete(MeetingSummary(summary = "old meeting"))
        advanceUntilIdle()
        assertEquals("path-b", controller.state.value.sessionPath)
        assertEquals(AiSummaryPhase.LOADING, controller.state.value.phase)

        second.complete(MeetingSummary(summary = "new meeting"))
        advanceUntilIdle()
        assertEquals("new meeting", controller.state.value.summary?.summary)
    }

    @Test
    fun `refresh without configuration reports the setup error`() = runTest {
        val controller = AiSummaryController(
            scope = this,
            config = { null },
            summarizer = AiSummarizer { _, _, _ -> MeetingSummary(summary = "never") },
        )

        controller.refresh("p", "text", 0)
        advanceUntilIdle()

        assertEquals(AiSummaryPhase.ERROR, controller.state.value.phase)
        assertEquals(AiFailureKind.NOT_CONFIGURED, controller.state.value.failure?.kind)
    }

    @Test
    fun `unexpected exceptions become an unknown failure with a detail`() = runTest {
        val controller = AiSummaryController(
            scope = this,
            config = { config },
            summarizer = AiSummarizer { _, _, _ -> error("boom") },
        )

        controller.refresh("p", "text", 0)
        advanceUntilIdle()

        assertEquals(AiFailureKind.UNKNOWN, controller.state.value.failure?.kind)
        assertTrue(controller.state.value.failure?.detail?.contains("boom") == true)
    }
}
