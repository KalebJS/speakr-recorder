package dev.kalebjs.speakr.recorder.net

import dev.kalebjs.speakr.recorder.data.Tag
import java.io.File
import java.io.IOException
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.Response

/** Minimal Speakr REST API v1 client (Bearer token auth). */
class SpeakrApi(
    private val serverUrl: String,
    private val token: String,
    private val client: OkHttpClient = HttpClient.shared,
) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun req(url: String): Request.Builder =
        Request.Builder().url(url)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")

    /** Validate credentials; returns the user's display name. */
    @Throws(IOException::class, SpeakrException::class)
    fun me(): String = call(req("$serverUrl/api/v1/users/me").build()) { resp ->
        val body = resp.body?.string().orEmpty()
        val user = try {
            json.decodeFromString<MeDto>(body)
        } catch (_: Exception) {
            throw SpeakrException.Malformed()
        }
        user.name ?: user.username ?: "OK"
    }

    @Throws(IOException::class, SpeakrException::class)
    fun tags(): List<Tag> = call(req("$serverUrl/api/v1/tags").build()) { resp ->
        val body = resp.body?.string().orEmpty()
        // Speakr wraps the list: {"tags": [...]}. Accept both shapes.
        val envelope = try {
            json.decodeFromString<TagsDto>(body)
        } catch (_: Exception) {
            null
        }
        envelope?.tags ?: try {
            json.decodeFromString<List<Tag>>(body)
        } catch (_: Exception) {
            throw SpeakrException.Malformed()
        }
    }

    /** Upload a recording with optional tag ids. Throws on any non-2xx. */
    @Throws(IOException::class, SpeakrException::class)
    fun upload(file: File, tagIds: List<Long>) {
        val mime = when {
            file.name.endsWith(".m4a") || file.name.endsWith(".mp4") -> "audio/mp4"
            file.name.endsWith(".mp3") -> "audio/mpeg"
            file.name.endsWith(".ogg") -> "audio/ogg"
            else -> "application/octet-stream"
        }.toMediaTypeOrNull()

        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart(
                "file", file.name,
                file.asRequestBody(mime)
            )
            .addFormDataPart("file_last_modified", file.lastModified().toString())
        tagIds.forEachIndexed { i, id -> body.addFormDataPart("tag_ids[$i]", id.toString()) }

        call(req("$serverUrl/api/v1/recordings/upload").post(body.build()).build()) { resp ->
            resp.body?.string()
        }
    }

    /**
     * Execute a request and map every failure to a [SpeakrException] so callers
     * never have to inspect exception messages.
     */
    private fun <T> call(request: Request, read: (Response) -> T): T = try {
        client.newCall(request).execute().use { resp ->
            if (resp.code == 401) throw SpeakrException.Unauthorized()
            if (!resp.isSuccessful) {
                throw SpeakrException.Http(resp.code, resp.body?.string()?.take(200))
            }
            read(resp)
        }
    } catch (e: SpeakrException) {
        throw e
    } catch (e: IOException) {
        throw SpeakrException.Network(e)
    } catch (e: Exception) {
        throw SpeakrException.Malformed()
    }

    companion object {
        fun baseUrlOk(url: String): Boolean =
            url.startsWith("https://") || url.startsWith("http://")
    }
}

@Serializable
private data class MeDto(
    val name: String? = null,
    val username: String? = null,
)

@Serializable
private data class TagsDto(val tags: List<Tag> = emptyList())
