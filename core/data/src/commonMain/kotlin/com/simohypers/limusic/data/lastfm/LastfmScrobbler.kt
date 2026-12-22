package com.simohypers.limusic.data.lastfm

import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.logger.Logger
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.simohypers.limusic.lastfm.LASTFM_CONFIG_KEY
import com.simohypers.limusic.lastfm.LastfmOutcome
import com.simohypers.limusic.lastfm.LastfmTrack
import com.simohypers.limusic.lastfm.Resolved
import com.simohypers.limusic.lastfm.ScrobbleConfig
import com.simohypers.limusic.lastfm.ScrobbleTrack
import com.simohypers.limusic.lastfm.isLastfmAvailable
import com.simohypers.limusic.lastfm.resolve
import com.simohypers.limusic.lastfm.scrobble
import com.simohypers.limusic.lastfm.scrobbleAt
import com.simohypers.limusic.lastfm.updateNowPlaying
import com.simohypers.limusic.listenbrainz.LISTENBRAINZ_PROBLEM_KEY
import com.simohypers.limusic.listenbrainz.ListenbrainzOutcome
import com.simohypers.limusic.listenbrainz.ListenbrainzTrack
import com.simohypers.limusic.listenbrainz.submitListen
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

private const val TAG = "LastfmScrobbler"

/**
 * Desktop Limusic's scrobbler (src-tauri/src/lastfm.rs), for Last.fm and ListenBrainz both: one clock
 * and one config, sent to whichever is connected. A now-playing ping goes out when a track starts and
 * one scrobble once it has played the configured share or minutes, whichever comes first. What gets
 * sent is [resolve]d from the stored config at send time, so a rule saved mid-track already applies
 * to that track's scrobble.
 *
 * The threshold runs off the player's position, like desktop: seeking forward can trigger it early.
 * ponytail: position-based threshold and no offline queue, both as desktop; revisit if scrobbles
 * visibly go missing.
 */
class LastfmScrobbler(
    private val dataStoreManager: DataStoreManager,
) {
    private val mutex = Mutex()
    private var track: ScrobbleTrack? = null
    private var durationSec = 0.0
    private var startedAt = 0L
    private var scrobbled = false

    /**
     * The player moved to [t]. [restart] is repeat-one playing the same track again, which is a new
     * listen; without it, a second report of the track already playing changes nothing.
     */
    @OptIn(ExperimentalTime::class)
    suspend fun onTrackStarted(
        t: ScrobbleTrack,
        restart: Boolean = false,
    ) {
        mutex.withLock {
            val same = track?.videoId == t.videoId
            if (same && !restart) return
            // The player may not report the length again for the same track.
            if (!same) durationSec = 0.0
            track = t
            startedAt = Clock.System.now().epochSeconds
            scrobbled = false
        }
        nowPlaying()
    }

    /**
     * Fuller metadata for the track already playing, from the database. Keeps the clock, and re-sends
     * now-playing when it brings an album the first one went out without (desktop's late album).
     */
    suspend fun updateTrack(t: ScrobbleTrack) {
        val gainedAlbum =
            mutex.withLock {
                val old = track?.takeIf { it.videoId == t.videoId } ?: return
                val merged =
                    old.copy(
                        title = t.title.ifBlank { old.title },
                        artists = t.artists.ifEmpty { old.artists },
                        album = t.album?.takeIf { it.isNotBlank() } ?: old.album,
                        isVideo = t.isVideo || old.isVideo,
                    )
                track = merged
                old.album.isNullOrBlank() && !merged.album.isNullOrBlank()
            }
        if (gainedAlbum) nowPlaying()
    }

    /** The player's length for the current track: the only real duration there is. */
    suspend fun onDuration(ms: Long) {
        if (ms > 0) mutex.withLock { durationSec = ms / 1000.0 }
    }

    /** Cheap on every tick: once scrobbled it is a field read. */
    suspend fun onProgress(positionMs: Long) {
        val cfg = config()
        mutex.withLock {
            if (scrobbled || track == null) return
            val at = scrobbleAt(durationSec, cfg) ?: return
            if (positionMs / 1000.0 < at) return
            // Latched before the network call, and even if it fails: never re-fire per tick.
            scrobbled = true
        }
        send(cfg, counts = true)
    }

    private suspend fun nowPlaying() {
        val cfg = config()
        if (cfg.nowPlaying) send(cfg, counts = false)
    }

    /**
     * Resolves the current track and hands it to each connected service, unless scrobbling is off or
     * the track is skipped. [counts] is the play itself, otherwise it is the now-playing ping. Both at
     * the same time, so a service that is down doesn't hold up the other.
     */
    private suspend fun send(
        cfg: ScrobbleConfig,
        counts: Boolean,
    ) {
        if (!cfg.enabled) return
        val sessionKey = if (isLastfmAvailable()) dataStoreManager.lastfmSessionKey.first() else ""
        val token = dataStoreManager.listenbrainzToken.first()
        if (sessionKey.isEmpty() && token.isEmpty()) return
        // Read together: the next track can start while these calls are out.
        val (t, at, sec) = mutex.withLock { Triple(track ?: return, startedAt, durationSec) }
        val r = resolve(t, cfg)
        if (r.skip != null) {
            Logger.d(TAG, "Not sent (${r.skip}): ${t.videoId}")
            return
        }
        coroutineScope {
            if (sessionKey.isNotEmpty()) {
                launch {
                    val song = LastfmTrack(r.artist, r.title, r.album.ifEmpty { null }, durationSeconds = sec.toInt().takeIf { it > 0 })
                    if (counts) {
                        log("track.scrobble", scrobble(sessionKey, song, at), r)
                    } else {
                        log("track.updateNowPlaying", updateNowPlaying(sessionKey, song), r)
                    }
                }
            }
            if (token.isNotEmpty()) {
                launch {
                    val song = ListenbrainzTrack(r.artist, r.title, r.album, t.videoId, (sec * 1000).toLong())
                    logListenbrainz(if (counts) "listen" else "playing now", submitListen(token, song, if (counts) at else null), r)
                }
            }
        }
    }

    private suspend fun config(): ScrobbleConfig = ScrobbleConfig.parse(dataStoreManager.getString(LASTFM_CONFIG_KEY).first())

    private suspend fun log(
        method: String,
        outcome: LastfmOutcome,
        r: Resolved,
    ) {
        when (outcome) {
            is LastfmOutcome.Ok -> Logger.d(TAG, "$method: ${r.artist} - ${r.title}")
            // Codes 1 and 2: Last.fm filtered the artist or track name, which is how bad metadata shows.
            is LastfmOutcome.Ignored -> Logger.w(TAG, "$method ignored (${outcome.code}): ${outcome.message}")
            is LastfmOutcome.Error -> {
                Logger.e(TAG, "$method failed (${outcome.code}): ${outcome.message}")
                // A dead session key: the user revoked access on last.fm. Signing out puts the
                // settings back to "connect" instead of failing silently forever.
                if (outcome.needsReauth) dataStoreManager.setLastfmSession(sessionKey = "", username = "")
            }
        }
    }

    /**
     * A refusal is kept for the settings page to show instead of signing out: ListenBrainz takes the
     * token of an account with an unverified email at connect and then refuses every listen from it,
     * so a sign-out would only loop.
     */
    private suspend fun logListenbrainz(
        what: String,
        outcome: ListenbrainzOutcome,
        r: Resolved,
    ) {
        val problem =
            when (outcome) {
                is ListenbrainzOutcome.Ok -> {
                    Logger.d(TAG, "ListenBrainz $what: ${r.artist} - ${r.title}")
                    ""
                }
                is ListenbrainzOutcome.Refused -> {
                    Logger.w(TAG, "ListenBrainz $what refused: ${outcome.problem}")
                    outcome.problem.name
                }
                is ListenbrainzOutcome.Failed -> {
                    Logger.e(TAG, "ListenBrainz $what failed: ${outcome.message}")
                    return
                }
            }
        if (dataStoreManager.getString(LISTENBRAINZ_PROBLEM_KEY).first().orEmpty() != problem) {
            dataStoreManager.putString(LISTENBRAINZ_PROBLEM_KEY, problem)
        }
    }
}
