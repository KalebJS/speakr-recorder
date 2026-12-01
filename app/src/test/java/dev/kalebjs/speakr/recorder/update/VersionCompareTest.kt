package dev.kalebjs.speakr.recorder.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionCompareTest {

    @Test
    fun `numeric segments compare as numbers`() {
        assertTrue(isNewer("v1.3.10", "1.3.9"))
        assertTrue(isNewer("v1.4", "1.3.99"))
        assertTrue(isNewer("v1.10.0", "1.9.9"))
    }

    @Test
    fun `equal versions are not newer`() {
        assertFalse(isNewer("v1.3.1", "1.3.1"))
        assertFalse(isNewer("1.3.1", "1.3.1.0"))
        assertFalse(isNewer("v1.3", "1.3.0"))
    }

    @Test
    fun `older versions are not newer`() {
        assertFalse(isNewer("v1.3.9", "1.3.10"))
        assertFalse(isNewer("v1.2", "1.3"))
    }

    @Test
    fun `malformed versions fail closed`() {
        assertFalse(isNewer("v", "1.3.1"))
        assertFalse(isNewer("v1.3.x", "1.3.1"))
        assertFalse(isNewer("", "1.3.1"))
        assertFalse(isNewer("v1.4", ""))
        assertFalse(isNewer("v99999999999999", "1.3.1"))
    }

    @Test
    fun `tag is trimmed and the v prefix is case-insensitive`() {
        assertTrue(isNewer(" v1.3.2 ", "1.3.1"))
        assertTrue(isNewer("V1.3.2", "1.3.1"))
    }

    @Test
    fun `leading zeros are numeric, not lexical`() {
        assertTrue(isNewer("v1.03.1", "1.3.0"))
        assertFalse(isNewer("v1.03.1", "1.3.1"))
    }

    @Test
    fun `extra local segments count as zero remotely`() {
        assertFalse(isNewer("v1.3.1", "1.3.1.1"))
        assertTrue(isNewer("v1.3.1.1", "1.3.1"))
    }
}
