package com.simohypers.limusic.data.listenbrainz

import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.lastfm.Resolved
import com.simohypers.limusic.lastfm.ScrobbleConfig
import com.simohypers.limusic.lastfm.ScrobbleTrack
import com.simohypers.limusic.lastfm.resolve
import com.simohypers.limusic.lastfm.scrobbleAt
import com.simohypers.limusic.listenbrainz.ListenbrainzOutcome
import com.simohypers.limusic.listenbrainz.ListenbrainzTrack
import com.simohypers.limusic.listenbrainz.scrobbleListenbrainz
import com.simohypers.limusic.listenbrainz.updateListenbrainzNowPlaying
import com.simohypers.limusic.logger.Logger
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

const val LISTENBRAINZ_CONFIG_KEY = "listenbrainz_config"
private const val TAG = "ListenbrainzScrobbler"

/**
 * Scrobbler engine for ListenBrainz: now-playing ping when a track starts and
 * a scrobble once it reaches the configured playback threshold.
 */
class ListenbrainzScrobbler(
    private val dataStoreManager: DataStoreManager,
) {
    private val mutex = Mutex()
    private var track: ScrobbleTrack? = null
    private var durationSec = 0.0
    private var startedAt = 0L
    private var scrobbled = false

    @OptIn(ExperimentalTime::class)
    suspend fun onTrackStarted(
        t: ScrobbleTrack,
        restart: Boolean = false,
    ) {
        mutex.withLock {
            val same = track?.videoId == t.videoId
            if (same && !restart) return
            if (!same) durationSec = 0.0
            track = t
            startedAt = Clock.System.now().epochSeconds
            scrobbled = false
        }
        nowPlaying()
    }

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

    suspend fun onDuration(ms: Long) {
        if (ms > 0) mutex.withLock { durationSec = ms / 1000.0 }
    }

    suspend fun onProgress(positionMs: Long) {
        val cfg = config()
        mutex.withLock {
            if (scrobbled || track == null) return
            val at = scrobbleAt(durationSec, cfg) ?: return
            if (positionMs / 1000.0 < at) return
            scrobbled = true
        }
        send(cfg) { token, r, t ->
            scrobbleListenbrainz(token, r.toListenbrainz(t), startedAt).also { log("scrobble", it, r) }
        }
    }

    private suspend fun nowPlaying() {
        val cfg = config()
        if (!cfg.nowPlaying) return
        send(cfg) { token, r, t ->
            updateListenbrainzNowPlaying(token, r.toListenbrainz(t)).also { log("updateNowPlaying", it, r) }
        }
    }

    private suspend fun send(
        cfg: ScrobbleConfig,
        call: suspend (token: String, r: Resolved, t: ScrobbleTrack) -> ListenbrainzOutcome,
    ) {
        if (!cfg.enabled) return
        val token = dataStoreManager.listenbrainzToken.first().takeIf { it.isNotEmpty() } ?: return
        val t = mutex.withLock { track } ?: return
        val r = resolve(t, cfg)
        if (r.skip != null) {
            Logger.d(TAG, "Not sent (${r.skip}): ${t.videoId}")
            return
        }
        call(token, r, t)
    }

    private suspend fun config(): ScrobbleConfig = ScrobbleConfig.parse(dataStoreManager.getString(LISTENBRAINZ_CONFIG_KEY).first())

    private fun Resolved.toListenbrainz(t: ScrobbleTrack) =
        ListenbrainzTrack(
            artist = artist,
            track = title,
            album = album.ifEmpty { null },
            durationSeconds = durationSec.toInt().takeIf { it > 0 },
        )

    private suspend fun log(
        method: String,
        outcome: ListenbrainzOutcome,
        r: Resolved,
    ) {
        when (outcome) {
            is ListenbrainzOutcome.Ok -> Logger.d(TAG, "$method: ${r.artist} - ${r.title}")
            is ListenbrainzOutcome.Error -> {
                Logger.e(TAG, "$method failed (${outcome.code}): ${outcome.message}")
                if (outcome.needsReauth) {
                    dataStoreManager.setListenbrainzSession(userToken = "", username = "")
                }
            }
        }
    }
}
