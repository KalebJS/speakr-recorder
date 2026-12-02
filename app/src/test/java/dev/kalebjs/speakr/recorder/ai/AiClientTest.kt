package dev.kalebjs.speakr.recorder.ai

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AiClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: AiClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = AiClient(OkHttpClient())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun baseUrl(): String = server.url("/v1").toString().trimEnd('/')

    private fun openAiConfig() = AiConfig(AiProvider.OPENAI, "sk-test", "gpt-4.1", baseUrl())

    private fun anthropicConfig() = AiConfig(AiProvider.ANTHROPIC, "sk-ant", "claude-opus-5-5", baseUrl())

    private fun chatBody(content: String): String =
        """{"choices":[{"message":{"content":${JsonPrimitive(content)}}}]}"""

    @Test
    fun `openai sends the key and transcript and parses the summary`() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                chatBody("""{"summary":"Ship Friday","key_points":["Launch"],"current_topic":"Release"}"""),
            ),
        )

        val summary = client.summarize(openAiConfig(), "Alice: ship Friday", 90)

        assertEquals("Ship Friday", summary.summary)
        assertEquals(listOf("Launch"), summary.keyPoints)
        assertEquals("Release", summary.currentTopic)

        val recorded = server.takeRequest()
        assertEquals("/v1/chat/completions", recorded.path)
        assertEquals("Bearer sk-test", recorded.getHeader("Authorization"))
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("\"stream\":false"))
        assertTrue(body.contains("Alice: ship Friday"))
        assertTrue(body.contains("current_topic"))
        assertTrue(body.contains("Meeting in progress"))
    }

    @Test
    fun `anthropic uses its native headers and messages shape`() = runBlocking {
        val inner = """{"summary":"Native"}"""
        server.enqueue(
            MockResponse().setBody("""{"content":[{"type":"text","text":${JsonPrimitive(inner)}}]}"""),
        )

        val summary = client.summarize(anthropicConfig(), "Bob: hello", 0)

        assertEquals("Native", summary.summary)
        val recorded = server.takeRequest()
        assertEquals("/v1/messages", recorded.path)
        assertEquals("sk-ant", recorded.getHeader("x-api-key"))
        assertEquals("2026-10-21", recorded.getHeader("anthropic-version"))
        assertNull(recorded.getHeader("Authorization"))
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("\"max_tokens\""))
        assertTrue(body.contains("\"system\""))
        assertTrue(body.contains("Bob: hello"))
        assertFalse(body.contains("stream"))
    }

    @Test
    fun `anthropic ignores thinking blocks`() = runBlocking {
        val inner = """{"summary":"Only text"}"""
        val body = """
            {"content":[
              {"type":"thinking","thinking":"ignore me"},
              {"type":"text","text":${JsonPrimitive(inner)}}
            ]}
        """.trimIndent()
        server.enqueue(MockResponse().setBody(body))

        val summary = client.summarize(anthropicConfig(), "x", 0)

        assertEquals("Only text", summary.summary)
    }

    @Test
    fun `model list filters non-chat models and dedupes`() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """
                {"data":[
                  {"id":"text-embedding-3-small"},
                  {"id":"whisper-1"},
                  {"id":"gpt-4.1"},
                  {"id":"gpt-4.1"}
                ]}
                """.trimIndent(),
            ),
        )

        val models = client.listModels(openAiConfig())

        assertEquals(listOf("gpt-4.1"), models.map { it.id })
        val recorded = server.takeRequest()
        assertEquals("/v1/models", recorded.path)
        assertEquals("Bearer sk-test", recorded.getHeader("Authorization"))
    }

    @Test
    fun `model list keeps display names`() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """
                {"data":[
                  {"id":"openai/gpt-5","name":"OpenAI: GPT-5"},
                  {"id":"openai/whisper","name":"Whisper"}
                ]}
                """.trimIndent(),
            ),
        )

        val models = client.listModels(
            AiConfig(AiProvider.OPENROUTER, "sk-or", "openai/gpt-5", baseUrl()),
        )

        assertEquals(1, models.size)
        assertEquals("openai/gpt-5", models.single().id)
        assertEquals("OpenAI: GPT-5", models.single().label)
    }

    @Test
    fun `model list accepts ollama's tags envelope`() = runBlocking {
        server.enqueue(
            MockResponse().setBody("""{"models":[{"name":"llama3.2:latest","model":"llama3.2:latest"}]}"""),
        )

        val models = client.listModels(AiConfig(AiProvider.OLLAMA, "", "llama3.2", baseUrl()))

        assertEquals("llama3.2:latest", models.single().id)
        assertNull(server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun `401 is unauthorized`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401))

        val error = runCatching { client.summarize(openAiConfig(), "x", 0) }.exceptionOrNull()

        assertTrue(error is AiException.Unauthorized)
    }

    @Test
    fun `429 is rate limited`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(429))

        val error = runCatching { client.summarize(openAiConfig(), "x", 0) }.exceptionOrNull()

        assertTrue(error is AiException.RateLimited)
    }

    @Test
    fun `500 keeps the code and body for diagnostics`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500).setBody("boom"))

        val error = runCatching { client.summarize(openAiConfig(), "x", 0) }.exceptionOrNull()

        assertTrue(error is AiException.Http)
        assertEquals(500, (error as AiException.Http).code)
        assertEquals("boom", error.body)
        assertEquals("boom", error.toFailure().detail)
    }

    @Test
    fun `connection failure is a network error`() = runBlocking {
        val config = openAiConfig()
        server.shutdown()

        val error = runCatching { client.summarize(config, "x", 0) }.exceptionOrNull()

        assertTrue(error is AiException.Network)
    }

    @Test
    fun `empty transcript is rejected without a request`() = runBlocking {
        val error = runCatching { client.summarize(openAiConfig(), "   ", 0) }.exceptionOrNull()

        assertTrue(error is AiException.NoTranscript)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `malformed response is a typed error`() = runBlocking {
        server.enqueue(MockResponse().setBody("not json"))

        val error = runCatching { client.summarize(openAiConfig(), "x", 0) }.exceptionOrNull()

        assertTrue(error is AiException.Malformed)
    }

    @Test
    fun `in-body provider errors keep their message`() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"error":{"message":"model not found"}}"""))

        val error = runCatching { client.summarize(openAiConfig(), "x", 0) }.exceptionOrNull()

        assertTrue(error is AiException.Malformed)
        assertEquals("model not found", (error as AiException.Malformed).detail)
    }
}
