package com.simohypers.limusic.listenbrainz

import com.simohypers.limusic.ktorext.getEngine
import com.simohypers.limusic.logger.Logger
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

private const val TAG = "ListenbrainzClient"
private const val BASE_URL = "https://api.listenbrainz.org/1"

internal object ListenbrainzClient {
    private val json = Json { ignoreUnknownKeys = true }

    private val client =
        HttpClient(getEngine()) {
            install(HttpTimeout) {
                connectTimeoutMillis = 15_000
                requestTimeoutMillis = 15_000
                socketTimeoutMillis = 15_000
            }
        }

    private fun JsonObject.stringOrNull(key: String): String? = this[key]?.jsonPrimitive?.content

    private fun JsonObject.booleanOrNull(key: String): Boolean? = this[key]?.jsonPrimitive?.content?.toBooleanStrictOrNull()

    private fun JsonObject.longOrNull(key: String): Long? = this[key]?.jsonPrimitive?.content?.toLongOrNull()

    suspend fun validateToken(token: String): ListenbrainzAuth {
        val (status, body) =
            runCatching {
                val response =
                    client.get("$BASE_URL/validate-token?token=$token") {
                        header("Authorization", "Token $token")
                    }
                response.status.value to response.bodyAsText()
            }.onFailure {
                if (it is CancellationException) throw it
                Logger.e(TAG, "validateToken failed: ${it.message}")
            }.getOrNull() ?: return ListenbrainzAuth.Pending

        val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return ListenbrainzAuth.Invalid("Malformed response")

        val valid = obj.booleanOrNull("valid") ?: false
        val userName = obj.stringOrNull("user_name")
        val message = obj.stringOrNull("message") ?: "Invalid token"

        return if (valid && !userName.isNullOrEmpty()) {
            ListenbrainzAuth.Valid(userName)
        } else {
            ListenbrainzAuth.Invalid(message)
        }
    }

    suspend fun updateNowPlaying(
        userToken: String,
        track: ListenbrainzTrack,
    ): ListenbrainzOutcome = submitListen(userToken, track, listenType = "playing_now", listenedAt = null)

    suspend fun scrobble(
        userToken: String,
        track: ListenbrainzTrack,
        listenedAt: Long,
    ): ListenbrainzOutcome = submitListen(userToken, track, listenType = "single", listenedAt = listenedAt)

    private suspend fun submitListen(
        userToken: String,
        track: ListenbrainzTrack,
        listenType: String,
        listenedAt: Long?,
    ): ListenbrainzOutcome {
        val trackMetadata =
            buildJsonObject {
                put("artist_name", track.artist)
                put("track_name", track.track)
                track.album?.takeIf { it.isNotBlank() }?.let { put("release_name", it) }
                val additionalInfo =
                    buildJsonObject {
                        put("music_service", "Limusic")
                        track.durationSeconds?.takeIf { it > 0 }?.let { put("duration", it) }
                        track.albumArtist?.takeIf { it.isNotBlank() }?.let { put("artist_names", buildJsonArray { add(JsonPrimitive(it)) }) }
                    }
                put("additional_info", additionalInfo)
            }

        val listenPayload =
            buildJsonObject {
                if (listenedAt != null) {
                    put("listened_at", listenedAt)
                }
                put("track_metadata", trackMetadata)
            }

        val bodyJson =
            buildJsonObject {
                put("listen_type", listenType)
                put("payload", buildJsonArray { add(listenPayload) })
            }

        val (statusCode, body) =
            runCatching {
                val response =
                    client.post("$BASE_URL/submit-listens") {
                        header("Authorization", "Token $userToken")
                        contentType(ContentType.Application.Json)
                        setBody(bodyJson.toString())
                    }
                response.status.value to response.bodyAsText()
            }.onFailure {
                if (it is CancellationException) throw it
                Logger.e(TAG, "submitListen ($listenType) failed: ${it.message}")
            }.getOrNull() ?: return ListenbrainzOutcome.Error(-1, "Network error")

        if (statusCode in 200..299) {
            return ListenbrainzOutcome.Ok
        }

        val errorObj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
        val message = errorObj?.stringOrNull("message") ?: errorObj?.stringOrNull("error") ?: "HTTP $statusCode"

        return ListenbrainzOutcome.Error(statusCode, message)
    }

    suspend fun getProfile(username: String): ListenbrainzProfile? {
        val (status, body) =
            runCatching {
                val response = client.get("$BASE_URL/user/$username/listen-count")
                response.status.value to response.bodyAsText()
            }.getOrNull() ?: return null

        if (status != 200) return null

        val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val payload = obj["payload"]?.jsonObject ?: return null
        val count = payload.longOrNull("count") ?: 0L

        return ListenbrainzProfile(username = username, listenCount = count)
    }
}
