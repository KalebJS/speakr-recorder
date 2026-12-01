package dev.kalebjs.speakr.recorder.data

import dev.kalebjs.speakr.recorder.data.PendingUpload
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class UploadQueueFileTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val json = Json { ignoreUnknownKeys = true }
    private lateinit var file: File
    private lateinit var store: UploadQueueFile

    @Before
    fun setUp() {
        file = File(temp.root, "upload_queue.json")
        store = UploadQueueFile(file, json)
    }

    private fun entry(
        path: String,
        attempts: Int = 0,
        abandoned: Boolean = false,
    ) = PendingUpload(
        path = path,
        tagIds = listOf(1L, 2L),
        attempts = attempts,
        lastAttemptAt = 42L,
        wifiOnly = true,
        holdForReview = true,
        abandoned = abandoned,
    )

    @Test
    fun `round trip preserves every field`() {
        val items = listOf(entry("/r/a.m4a"), entry("/r/b.m4a", attempts = 3, abandoned = true))

        store.save(items)

        assertEquals(items, store.load())
    }

    @Test
    fun `missing file is an empty queue`() {
        assertTrue(store.load().isEmpty())
    }

    @Test
    fun `queue written by an older version still loads`() {
        file.writeText(
            """[{"path":"/r/a.m4a","tagIds":[7],"createdAt":123,"attempts":2,"lastAttemptAt":5,"wifiOnly":true,"holdForReview":false}]"""
        )

        val loaded = store.load()

        assertEquals(1, loaded.size)
        assertEquals("/r/a.m4a", loaded[0].path)
        assertEquals(listOf(7L), loaded[0].tagIds)
        assertEquals(2, loaded[0].attempts)
        assertFalse(loaded[0].abandoned)
    }

    @Test
    fun `corrupt file is quarantined instead of discarded`() {
        file.writeText("[{not valid json")

        assertTrue(store.load().isEmpty())

        val corrupt = File(temp.root, "upload_queue.json.corrupt")
        assertTrue("corrupt copy should exist", corrupt.exists())
        assertEquals("[{not valid json", corrupt.readText())
        assertFalse("bad file should be moved away", file.exists())
    }

    @Test
    fun `save replaces the previous queue and leaves no temp file`() {
        store.save(listOf(entry("/r/a.m4a")))

        store.save(listOf(entry("/r/b.m4a")))

        assertEquals(listOf(entry("/r/b.m4a")), store.load())
        assertFalse(File(temp.root, "upload_queue.json.tmp").exists())
    }

    @Test
    fun `concurrent saves serialize into one valid queue`() {
        val pool = Executors.newFixedThreadPool(8)
        val start = CountDownLatch(1)
        val futures = (0 until 64).map { i ->
            pool.submit {
                start.await()
                store.save(listOf(entry("/r/$i.m4a")))
            }
        }

        start.countDown()
        futures.forEach { it.get(10, TimeUnit.SECONDS) }
        pool.shutdown()

        val loaded = store.load()
        assertEquals(1, loaded.size)
        assertTrue(loaded[0].path.matches(Regex("/r/\\d+\\.m4a")))
    }

    @Test
    fun `readers never observe a half-written queue`() {
        store.save(listOf(entry("/r/initial.m4a")))
        val stop = AtomicBoolean(false)
        val failures = Collections.synchronizedList(mutableListOf<String>())
        val readers = (0 until 4).map {
            Thread {
                while (!stop.get()) {
                    val loaded = store.load()
                    if (loaded.size != 1 || !loaded[0].path.startsWith("/r/")) {
                        failures.add("unexpected load: $loaded")
                    }
                    Thread.yield()
                }
            }.apply { start() }
        }

        repeat(200) { i -> store.save(listOf(entry("/r/$i.m4a"))) }
        stop.set(true)
        readers.forEach { it.join(10_000) }

        assertTrue("a reader did not stop", readers.none { it.isAlive })
        assertTrue(failures.toString(), failures.isEmpty())
        assertFalse(
            "no read should have quarantined the queue",
            File(temp.root, "upload_queue.json.corrupt").exists()
        )
    }
}
