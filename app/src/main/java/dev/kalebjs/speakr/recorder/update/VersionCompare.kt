package dev.kalebjs.speakr.recorder.update

/**
 * True when [remoteTag] (e.g. "v1.3.10") is strictly newer than
 * [localVersion] (e.g. "1.3.1").
 *
 * Missing segments count as zero, so "1.4" > "1.3.99". A non-numeric segment
 * fails closed (returns false) rather than showing a bogus update banner.
 */
fun isNewer(remoteTag: String, localVersion: String): Boolean {
    val remote = parseVersion(remoteTag) ?: return false
    val local = parseVersion(localVersion) ?: return false
    val segments = maxOf(remote.size, local.size)
    for (i in 0 until segments) {
        val r = remote.getOrElse(i) { 0 }
        val l = local.getOrElse(i) { 0 }
        if (r != l) return r > l
    }
    return false
}

private fun parseVersion(version: String): List<Int>? {
    val bare = version.trim().removePrefix("v").removePrefix("V")
    if (bare.isEmpty()) return null
    return bare.split('.').map { it.toIntOrNull() ?: return null }
}
