package dev.kalebjs.speakr.recorder.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class RecordingFilesTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val stamp = "20261201-120000-123"

    @Test
    fun `reserves the plain name first`() {
        val file = reserveRecordingFile(temp.root, stamp)

        assertEquals("speakr-$stamp.m4a", file.name)
        assertTrue(file.exists())
        assertEquals(0L, file.length())
    }

    @Test
    fun `same-millisecond starts get a numeric suffix`() {
        val first = reserveRecordingFile(temp.root, stamp)
        val second = reserveRecordingFile(temp.root, stamp)
        val third = reserveRecordingFile(temp.root, stamp)

        assertEquals("speakr-$stamp.m4a", first.name)
        assertEquals("speakr-$stamp-2.m4a", second.name)
        assertEquals("speakr-$stamp-3.m4a", third.name)
        assertTrue(second.exists())
        assertTrue(third.exists())
    }

    @Test
    fun `an existing recording is never overwritten`() {
        val first = reserveRecordingFile(temp.root, stamp)
        first.writeText("existing audio")

        val second = reserveRecordingFile(temp.root, stamp)

        assertEquals("existing audio", first.readText())
        assertEquals("speakr-$stamp-2.m4a", second.name)
    }

    @Test(expected = IOException::class)
    fun `fails cleanly when the directory is missing`() {
        reserveRecordingFile(File(temp.root, "missing"), stamp)
    }
}
