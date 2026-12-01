package dev.kalebjs.speakr.recorder.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class UploadQueueRepositoryTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val json = Json { ignoreUnknownKeys = true }
    private lateinit var file: UploadQueueFile

    @Before
    fun setUp() {
        file = UploadQueueFile(File(temp.root, "upload_queue.json"), json)
    }

    @Test
    fun `mutation before explicit load does not erase the stored queue`() = runTest {
        file.save(listOf(PendingUpload(path = "/rec/a.m4a", tagIds = listOf(1))))

        val repo = UploadQueueRepository(file, this)
        repo.mutate { it.add(PendingUpload(path = "/rec/b.m4a", tagIds = emptyList())) }

        assertEquals(
            listOf("/rec/a.m4a", "/rec/b.m4a"),
            file.load().map { it.path },
        )
    }

    @Test
    fun `enqueue is idempotent by path`() = runTest {
        val repo = UploadQueueRepository(file, this)
        val entry = PendingUpload(path = "/rec/a.m4a", tagIds = listOf(1))

        repo.enqueue(entry)
        repo.enqueue(entry.copy(tagIds = listOf(2)))

        assertEquals(listOf(entry), repo.entries.value)
    }

    @Test
    fun `update replaces the matching entry`() = runTest {
        val repo = UploadQueueRepository(file, this)
        repo.enqueue(PendingUpload(path = "/rec/a.m4a", tagIds = listOf(1)))

        repo.update(PendingUpload(path = "/rec/a.m4a", tagIds = listOf(2), attempts = 3))

        assertEquals(listOf(2L), repo.entries.value.single().tagIds)
        assertEquals(3, repo.entries.value.single().attempts)
    }

    @Test
    fun `remove drops the entry from memory and disk`() = runTest {
        val repo = UploadQueueRepository(file, this)
        repo.enqueue(PendingUpload(path = "/rec/a.m4a", tagIds = emptyList()))
        repo.enqueue(PendingUpload(path = "/rec/b.m4a", tagIds = emptyList()))

        repo.remove("/rec/a.m4a")

        assertEquals(listOf("/rec/b.m4a"), repo.entries.value.map { it.path })
        assertEquals(listOf("/rec/b.m4a"), file.load().map { it.path })
    }
}
