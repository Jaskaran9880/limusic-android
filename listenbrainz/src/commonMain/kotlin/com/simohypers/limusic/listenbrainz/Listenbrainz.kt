package com.simohypers.limusic.listenbrainz

import com.simohypers.limusic.logger.Logger

/** A logged-in ListenBrainz user session. */
data class ListenbrainzSession(
    val username: String,
    val userToken: String,
)

/** What the app knows about a track, in the shape ListenBrainz parameters expect. */
data class ListenbrainzTrack(
    val artist: String,
    val track: String,
    val album: String? = null,
    val albumArtist: String? = null,
    val durationSeconds: Int? = null,
)

/** The outcome of a ListenBrainz API write call. */
sealed interface ListenbrainzOutcome {
    data object Ok : ListenbrainzOutcome

    data class Error(
        val code: Int,
        val message: String,
    ) : ListenbrainzOutcome {
        val needsReauth: Boolean get() = code == 401 || code == 403
        val retryable: Boolean get() = code == 429 || code in 500..599
    }
}

/** Outcome of validating a user token. */
sealed interface ListenbrainzAuth {
    data class Valid(
        val username: String,
    ) : ListenbrainzAuth

    data object Pending : ListenbrainzAuth

    data class Invalid(
        val message: String,
    ) : ListenbrainzAuth
}

private const val TAG = "Listenbrainz"

/** Validates the user token against ListenBrainz API. */
suspend fun validateListenbrainzToken(token: String): ListenbrainzAuth {
    if (token.isBlank()) return ListenbrainzAuth.Invalid("Token is empty")
    return ListenbrainzClient.validateToken(token)
}

/** Sends 'playing_now' to ListenBrainz. */
suspend fun updateListenbrainzNowPlaying(
    userToken: String,
    track: ListenbrainzTrack,
): ListenbrainzOutcome {
    if (userToken.isBlank()) return ListenbrainzOutcome.Error(401, "ListenBrainz token is empty")
    return ListenbrainzClient.updateNowPlaying(userToken, track)
}

/** Sends a scrobble ('single' listen) to ListenBrainz. */
suspend fun scrobbleListenbrainz(
    userToken: String,
    track: ListenbrainzTrack,
    listenedAtEpochSeconds: Long,
): ListenbrainzOutcome {
    if (userToken.isBlank()) return ListenbrainzOutcome.Error(401, "ListenBrainz token is empty")
    return ListenbrainzClient.scrobble(userToken, track, listenedAtEpochSeconds)
}

/** Profile info from ListenBrainz. */
data class ListenbrainzProfile(
    val username: String,
    val listenCount: Long,
)

suspend fun getListenbrainzProfile(username: String): ListenbrainzProfile? {
    if (username.isBlank()) return null
    return ListenbrainzClient.getProfile(username)
}
