package com.simohypers.limusic.viewModel

import com.eygraber.uri.Uri
import com.simohypers.limusic.common.AppVisible
import com.simohypers.limusic.common.Config.SONG_CLICK
import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.mediaservice.handler.MediaPlayerHandler
import com.simohypers.limusic.domain.mediaservice.handler.PlaylistType
import com.simohypers.limusic.domain.mediaservice.handler.QueueData
import com.simohypers.limusic.domain.repository.SongRepository
import com.simohypers.limusic.domain.repository.StreamRepository
import com.simohypers.limusic.domain.utils.Resource
import com.simohypers.limusic.domain.utils.toTrack
import com.simohypers.limusic.logger.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.added_to_queue
import limusic.composeapp.generated.resources.could_not_load_song_info
import limusic.composeapp.generated.resources.play_next
import limusic.composeapp.generated.resources.shared
import multiplatform.network.cmptoast.ToastDuration
import multiplatform.network.cmptoast.ToastGravity
import multiplatform.network.cmptoast.showToast
import org.jetbrains.compose.resources.getString

/**
 * Handles opened song links process-wide, since SharedViewModel is recreated with MainActivity and
 * links from other apps are handled without it. Queueing a song or failing to find it is reported
 * with a toast, like the song menu's Play next and Add to queue, or through [backgroundReporter]
 * while Limusic is off screen. Only call it from the main thread.
 */
class SharedLinkHandler(
    private val dataStoreManager: DataStoreManager,
    private val songRepository: SongRepository,
    private val streamRepository: StreamRepository,
    private val mediaPlayerHandler: MediaPlayerHandler,
    private val backgroundReporter: SharedLinkReporter?,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _pending = MutableStateFlow<PendingSharedLink?>(null)
    private var lookup: Deferred<Track?>? = null
    private var lastId = 0L

    /** A link awaiting the user's choice; shown as a dialog while set. */
    val pending: StateFlow<PendingSharedLink?> = _pending.asStateFlow()

    /** The saved choice while something is playing or paused, otherwise Play now. */
    suspend fun action(): String {
        val nowPlaying = mediaPlayerHandler.nowPlayingState
        // On a cold start the last queue is still being put back. Deciding before it is there would
        // play over it, and it would be gone for good.
        if (mediaPlayerHandler.queueData.value?.queueState == QueueData.StateSource.STATE_CREATED && hasSavedQueue()) {
            withTimeoutOrNull(RESTORE_WAIT_MS) { nowPlaying.first { it.isNotEmpty() } }
        }
        return if (nowPlaying.value.isNotEmpty()) {
            dataStoreManager.sharedLinkAction.first()
        } else {
            DataStoreManager.SHARED_LINK_ACTION_PLAY_NOW
        }
    }

    private suspend fun hasSavedQueue(): Boolean =
        songRepository
            .getSavedQueue()
            .firstOrNull()
            ?.firstOrNull()
            ?.listTrack
            ?.isNotEmpty() == true

    /** Looks up [videoId], applies [action] and reports the outcome. */
    suspend fun handle(
        videoId: String,
        action: String,
    ) {
        complete(action, find(videoId))
    }

    /** [handle] without waiting, for callers that may be gone before the song loads. */
    fun queue(
        videoId: String,
        action: String,
    ) {
        scope.launch { handle(videoId, action) }
    }

    /** Shows the dialog for [videoId] while its song loads. Returns the pending link's id. */
    fun ask(videoId: String): Long {
        lookup?.cancel()
        val id = ++lastId
        val job = scope.async { find(videoId) }
        lookup = job
        _pending.value = PendingSharedLink(id, videoId)
        scope.launch {
            val track = job.await()
            val song = if (track != null) SongLookup.Found(track) else SongLookup.Failed
            _pending.update { if (it?.id == id) it.copy(song = song) else it }
        }
        return id
    }

    fun setRemember(remember: Boolean) {
        _pending.update { it?.copy(remember = remember) }
    }

    /** Applies the dialog's choice, waiting for the lookup if needed. */
    fun answer(action: String) {
        val link = _pending.value ?: return
        val job = lookup ?: return
        lookup = null
        _pending.value = null
        scope.launch {
            if (link.remember) dataStoreManager.setSharedLinkAction(action)
            complete(action, job.await())
        }
    }

    /** Closes the dialog without doing anything, unless a newer link has replaced link [id]. */
    fun cancel(id: Long) {
        if (_pending.value?.id != id) return
        lookup?.cancel()
        lookup = null
        _pending.value = null
    }

    private suspend fun complete(
        action: String,
        track: Track?,
    ) {
        if (track == null) return report(getString(Res.string.could_not_load_song_info))
        perform(action, track)
        when (action) {
            DataStoreManager.SHARED_LINK_ACTION_PLAY_NEXT -> report(getString(Res.string.play_next))
            DataStoreManager.SHARED_LINK_ACTION_ADD_TO_QUEUE -> report(getString(Res.string.added_to_queue))
        }
    }

    private fun report(message: String) {
        if (backgroundReporter != null && !AppVisible.state.value) return backgroundReporter.report(message)
        showToast(message = message, duration = ToastDuration.Short, gravity = ToastGravity.Bottom)
    }

    /** Plays [track] in a "Shared" radio queue so autoplay continues from it. */
    private suspend fun play(track: Track) {
        mediaPlayerHandler.setQueueData(
            QueueData.Data(
                listTracks = arrayListOf(track),
                firstPlayedTrack = track,
                playlistId = "RDAMVM${track.videoId}",
                playlistName = getString(Res.string.shared),
                playlistType = PlaylistType.RADIO,
                continuation = null,
            ),
        )
        mediaPlayerHandler.loadMediaItem(track, SONG_CLICK)
    }

    private suspend fun perform(
        action: String,
        track: Track,
    ) {
        when (action) {
            DataStoreManager.SHARED_LINK_ACTION_PLAY_NEXT -> mediaPlayerHandler.playNext(listOf(track), null)
            DataStoreManager.SHARED_LINK_ACTION_ADD_TO_QUEUE -> mediaPlayerHandler.addToQueue(listOf(track), null)
            else -> play(track)
        }
    }

    /** Looks the song up in the library, then YouTube. */
    private suspend fun find(videoId: String): Track? =
        songRepository.getSongById(videoId).firstOrNull()?.toTrack()
            ?: streamRepository.getFullMetadata(videoId).firstOrNull().let { response ->
                if (response is Resource.Success && response.data != null) {
                    response.data
                } else {
                    Logger.w(TAG, "Load shared media item error: ${response?.message}")
                    null
                }
            }

    private companion object {
        const val TAG = "SharedLinkHandler"
        const val RESTORE_WAIT_MS = 3_000L
    }
}

/** A link awaiting the dialog. [id] tells apart repeat opens of the same song. */
data class PendingSharedLink(
    val id: Long,
    val videoId: String,
    val song: SongLookup = SongLookup.Loading,
    val remember: Boolean = false,
)

sealed interface SongLookup {
    data object Loading : SongLookup

    data class Found(
        val track: Track,
    ) : SongLookup

    data object Failed : SongLookup
}

/** The video a YouTube song link (youtube.com/watch?v=…, youtu.be/…) points at; null for any other link. */
fun songLinkVideoId(link: Uri): String? {
    val path = link.pathSegments.firstOrNull()
    return when {
        path in setOf("playlist", "channel", "c") -> null
        path == "watch" -> link.getQueryParameter("v")
        link.host == "youtu.be" -> path
        else -> null
    }
}

/** Shows a link's outcome while Limusic is off screen. */
fun interface SharedLinkReporter {
    fun report(message: String)
}
