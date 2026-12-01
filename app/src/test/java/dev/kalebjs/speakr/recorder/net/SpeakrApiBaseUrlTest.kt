package dev.kalebjs.speakr.recorder.net

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeakrApiBaseUrlTest {

    @Test
    fun `accepts http and https URLs`() {
        assertTrue(SpeakrApi.baseUrlOk("http://192.168.1.20:5000"))
        assertTrue(SpeakrApi.baseUrlOk("https://speakr.example.com"))
    }

    @Test
    fun `rejects other schemes and bare hosts`() {
        assertFalse(SpeakrApi.baseUrlOk("ftp://speakr.example.com"))
        assertFalse(SpeakrApi.baseUrlOk("speakr.example.com"))
        assertFalse(SpeakrApi.baseUrlOk(""))
    }
}
