package com.simohypers.limusic.listenbrainz

import com.simohypers.limusic.common.isLocalSong
import com.simohypers.limusic.ktorext.getEngine
import com.simohypers.limusic.logger.Logger
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** What the app knows about a track, in the shape a listen needs. */
data class ListenbrainzTrack(
    val artist: String,
    val track: String,
    val album: String,
    val videoId: String,
    /** 0 while the player hasn't reported a length. */
    val durationMs: Long,
)

/** Why ListenBrainz refuses this token's listens: something only the user can fix. */
enum class ListenbrainzProblem {
    /** The MetaBrainz account's email is unverified. */
    EMAIL,

    /** The token was reset on the website. */
    REJECTED,
}

/** The DataStore key naming the current [ListenbrainzProblem], empty when listens go through. */
const val LISTENBRAINZ_PROBLEM_KEY = "listenbrainz_problem"

sealed interface ListenbrainzOutcome {
    data object Ok : ListenbrainzOutcome

    data class Refused(
        val problem: ListenbrainzProblem,
    ) : ListenbrainzOutcome

    /** A hiccup, or a listen ListenBrainz didn't like: says nothing about the account. */
    data class Failed(
        val message: String,
    ) : ListenbrainzOutcome
}

sealed interface ListenbrainzAuth {
    data class Valid(
        val username: String,
    ) : ListenbrainzAuth

    data object Invalid : ListenbrainzAuth

    data object Unreachable : ListenbrainzAuth
}

private const val TAG = "Listenbrainz"
private const val ROOT = "https://api.listenbrainz.org/1"

private var appVersion = ""

/** Hands the module the app's version, which goes out with every listen. */
fun configListenbrainz(version: String) {
    appVersion = version
}

// Lazy: built on the first request, after [configListenbrainz].
private val client by lazy {
    HttpClient(getEngine()) {
        install(HttpTimeout) {
            connectTimeoutMillis = 15_000
            requestTimeoutMillis = 15_000
            socketTimeoutMillis = 15_000
        }
        install(UserAgent) { agent = "Limusic/$appVersion (https://github.com/SimoHypers/limusic-android)" }
    }
}

/** The status and body of one call, or null when no answer came back. */
private suspend fun call(
    what: String,
    request: suspend () -> HttpResponse,
): Pair<Int, String>? =
    runCatching { request().let { it.status.value to it.bodyAsText() } }
        .onFailure {
            if (it is CancellationException) throw it
            Logger.e(TAG, "$what: request failed: ${it.message}")
        }.getOrNull()

private fun parse(body: String): JsonObject? = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()

private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

/** Whose token this is. Asked before a token is stored, so a typo is an error and not a silent nothing. */
suspend fun validateListenbrainzToken(token: String): ListenbrainzAuth {
    // Anything else can't go in a header, so it would read as a network failure.
    if (token.isEmpty() || token.any { it !in '!'..'~' }) return ListenbrainzAuth.Invalid
    val (status, body) =
        call("validate-token") { client.get("$ROOT/validate-token") { header("Authorization", "Token $token") } }
            ?: return ListenbrainzAuth.Unreachable
    return readValidation(status, body)
}

/** A bad token is a 200 with `valid: false`; anything that isn't this API talking is not the token's fault. */
internal fun readValidation(
    status: Int,
    body: String,
): ListenbrainzAuth {
    val answer = parse(body)
    val user = answer?.string("user_name")
    return when {
        answer?.string("valid") == "true" && !user.isNullOrEmpty() -> ListenbrainzAuth.Valid(user)
        answer?.string("valid") == "false" || status == 401 -> ListenbrainzAuth.Invalid
        else -> ListenbrainzAuth.Unreachable
    }
}

/** Sends one listen that started at [listenedAt] (epoch seconds), or a now-playing ping when it is null. */
suspend fun submitListen(
    token: String,
    track: ListenbrainzTrack,
    listenedAt: Long?,
): ListenbrainzOutcome {
    val payload =
        buildJsonObject {
            put("listen_type", if (listenedAt == null) "playing_now" else "single")
            putJsonArray("payload") {
                addJsonObject {
                    listenedAt?.let { put("listened_at", it) }
                    put("track_metadata", trackMetadata(track, appVersion))
                }
            }
        }
    val (status, body) =
        call("submit-listens") {
            client.post("$ROOT/submit-listens") {
                header("Authorization", "Token $token")
                contentType(ContentType.Application.Json)
                setBody(payload.toString())
            }
        } ?: return ListenbrainzOutcome.Failed("no answer")
    if (status in 200..299) return ListenbrainzOutcome.Ok
    return problemOf(status, body)?.let { ListenbrainzOutcome.Refused(it) } ?: ListenbrainzOutcome.Failed("HTTP $status: ${body.take(200)}")
}

/** Desktop's `track_metadata` (src-tauri/src/listenbrainz.rs). A file on the phone has no URL to name. */
internal fun trackMetadata(
    track: ListenbrainzTrack,
    version: String,
): JsonObject =
    buildJsonObject {
        put("artist_name", track.artist)
        put("track_name", track.track)
        if (track.album.isNotEmpty()) put("release_name", track.album)
        putJsonObject("additional_info") {
            put("media_player", "Limusic")
            put("submission_client", "Limusic")
            put("submission_client_version", version)
            if (track.durationMs > 0) put("duration_ms", track.durationMs)
            if (track.videoId.isNotEmpty() && !track.videoId.isLocalSong()) {
                put("music_service", "music.youtube.com")
                put("origin_url", "https://music.youtube.com/watch?v=${track.videoId}")
            }
        }
    }

/**
 * ListenBrainz answers 401 both for an unverified email and for a dead token, and validate-token
 * accepts the first.
 * shortcut: matched on the English body, a reworded one reads as REJECTED, which still tells the user something is wrong.
 */
internal fun problemOf(
    status: Int,
    body: String,
): ListenbrainzProblem? =
    when {
        status != 401 -> null
        "verified email" in body -> ListenbrainzProblem.EMAIL
        else -> ListenbrainzProblem.REJECTED
    }

/** How many listens [username] has, or null when ListenBrainz doesn't say. Public, so no token. */
suspend fun listenbrainzListenCount(username: String): Long? {
    val (_, body) = call("listen-count") { client.get("$ROOT/user/${username.encodeURLPathPart()}/listen-count") } ?: return null
    return ((parse(body)?.get("payload") as? JsonObject)?.get("count") as? JsonPrimitive)?.longOrNull
}

fun listenbrainzProfileUrl(username: String): String = "https://listenbrainz.org/user/${username.encodeURLPathPart()}/"
