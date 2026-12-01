package dev.kalebjs.speakr.recorder.net

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class SpeakrApiTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun api() = SpeakrApi(server.url("/").toString().trimEnd('/'), "test-token")

    @Test
    fun `me decodes a name`() {
        server.enqueue(MockResponse().setBody("""{"name":"Kaleb"}"""))

        assertEquals("Kaleb", api().me())
    }

    @Test
    fun `me falls back to username and skips null fields`() {
        server.enqueue(MockResponse().setBody("""{"name":null,"username":"kaleb"}"""))

        assertEquals("kaleb", api().me())
    }

    @Test
    fun `me surfaces malformed JSON as a typed error`() {
        server.enqueue(MockResponse().setBody("not json"))

        val error = runCatching { api().me() }.exceptionOrNull()
        assertTrue(error is SpeakrException.Malformed)
    }

    @Test
    fun `tags reads the envelope shape`() {
        server.enqueue(
            MockResponse().setBody("""{"tags":[{"id":1,"name":"work","color":"#ff0000"}]}"""),
        )

        val tags = api().tags()

        assertEquals(1, tags.size)
        assertEquals("work", tags.single().name)
    }

    @Test
    fun `tags also accepts a bare array`() {
        server.enqueue(MockResponse().setBody("""[{"id":2,"name":"home","color":null}]"""))

        assertEquals("home", api().tags().single().name)
    }

    @Test
    fun `401 is Unauthorized`() {
        server.enqueue(MockResponse().setResponseCode(401))

        val error = runCatching { api().me() }.exceptionOrNull()
        assertTrue(error is SpeakrException.Unauthorized)
    }

    @Test
    fun `500 is Http with the status code`() {
        server.enqueue(MockResponse().setResponseCode(500).setBody("boom"))

        val error = runCatching { api().me() }.exceptionOrNull()
        assertTrue(error is SpeakrException.Http)
        assertEquals(500, (error as SpeakrException.Http).code)
    }

    @Test
    fun `connection failure is Network`() {
        server.shutdown()

        val error = runCatching { api().me() }.exceptionOrNull()
        assertTrue(error is SpeakrException.Network)
    }

    @Test
    fun `upload succeeds on 2xx and throws on 401`() {
        val file = File.createTempFile("recording", ".m4a").apply {
            writeText("audio")
            deleteOnExit()
        }

        server.enqueue(MockResponse().setResponseCode(200))
        api().upload(file, listOf(1, 2))

        server.enqueue(MockResponse().setResponseCode(401))
        val error = runCatching { api().upload(file, emptyList()) }.exceptionOrNull()
        assertTrue(error is SpeakrException.Unauthorized)
    }
}
