package dev.kalebjs.speakr.recorder.update

import android.util.Log
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

/** Result of the release check: non-null when a newer release is published. */
data class UpdateInfo(val tag: String, val apkUrl: String)

/**
 * GitHub Releases lookup. Everything fails soft: network errors, rate limits,
 * and malformed payloads are logged and turned into null so the app never
 * crashes or spams the user.
 */
class UpdateChecker(
    private val client: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {

    /** Latest release newer than [currentVersion], or null. */
    fun latest(currentVersion: String, dismissedTag: String?): UpdateInfo? = try {
        val req = Request.Builder()
            .url(RELEASES_URL)
            .header("Accept", "application/vnd.github+json")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                Log.i(TAG, "check skipped: HTTP ${resp.code}")
                return null
            }
            val body = resp.body?.string() ?: return null
            val info = parseRelease(body) ?: return null
            if (info.tag == dismissedTag) return null
            if (isNewer(info.tag, currentVersion)) info else null
        }
    } catch (e: Exception) {
        Log.i(TAG, "check skipped: ${e.message}")
        null
    }

    private fun parseRelease(body: String): UpdateInfo? = try {
        val obj = json.parseToJsonElement(body).jsonObject
        val tag = obj["tag_name"]?.jsonPrimitive?.content ?: return null
        val assets = obj["assets"]?.jsonArray ?: return null
        var url: String? = null
        for (a in assets) {
            val asset = a.jsonObject
            if (asset["name"]?.jsonPrimitive?.content == APK_ASSET) {
                url = asset["browser_download_url"]?.jsonPrimitive?.content
                break
            }
        }
        if (url != null) UpdateInfo(tag, url) else null
    } catch (e: Exception) {
        Log.i(TAG, "malformed release payload skipped: ${e.message}")
        null
    }

    private companion object {
        const val TAG = "SelfUpdate"
        const val RELEASES_URL =
            "https://api.github.com/repos/KalebJS/speakr-recorder/releases/latest"
        const val APK_ASSET = "app-debug.apk"
    }
}
