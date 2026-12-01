package dev.kalebjs.speakr.recorder.audio

import java.io.File

/**
 * Reserve a fresh output name in [dir]. `createNewFile()` is the atomic claim
 * (so a name is never handed out twice); a numeric suffix covers the rare
 * same-millisecond collision.
 */
internal fun reserveRecordingFile(dir: File, stamp: String): File {
    var file = File(dir, "speakr-$stamp.m4a")
    var suffix = 2
    while (!file.createNewFile()) {
        require(suffix < 1000) { "Could not reserve recording file" }
        file = File(dir, "speakr-$stamp-$suffix.m4a")
        suffix++
    }
    return file
}
