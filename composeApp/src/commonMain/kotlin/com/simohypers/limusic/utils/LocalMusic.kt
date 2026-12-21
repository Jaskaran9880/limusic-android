package com.simohypers.limusic.utils

import com.simohypers.limusic.common.LOCAL_SONG
import com.simohypers.limusic.domain.data.entities.SongEntity

/** A music file on the phone, as Android's media library describes it. */
data class LocalAudio(
    val path: String,
    val title: String,
    /** Null when the file isn't tagged. */
    val artist: String?,
    /** Android names an untagged file's album after its folder. */
    val album: String,
    val albumId: Long,
    /** Disc times 1000 plus track, 0 when unknown. */
    val track: Int,
    val durationMs: Long,
    val cover: String,
)

class LocalSong(
    val song: SongEntity,
    /** Who it is filed under, null when the file doesn't say. */
    val artist: String?,
    val album: String,
    val albumId: Long,
    val track: Int,
)

class LocalAlbumCard(
    val id: Long,
    val title: String,
    val songs: List<LocalSong>,
) {
    val artists = songs.mapNotNull { it.artist }.distinct()
    val cover = songs.first().song.thumbnails
}

class LocalArtistCard(
    val name: String,
    val songs: List<LocalSong>,
) {
    val cover = songs.first().song.thumbnails
}

/** The Local music page's three lists, grouped by the desktop app's rules. */
class LocalMusic(
    files: List<LocalAudio>,
) {
    // A clip (a ringtone, a sent recording) is short and on no album.
    private val music = files.filter { it.track > 0 || it.durationMs <= 0 || it.durationMs >= 30_000 }

    /** One cover per album, in the order the files came. */
    val covers: List<String> = music.distinctBy { it.albumId }.map { it.cover }

    /** By artist, then album, then place on it. Files that name no artist come last. */
    val songs: List<LocalSong> =
        music
            .map { it.toSong() }
            .sortedWith(
                compareBy<LocalSong, String?>(nullsLast(String.CASE_INSENSITIVE_ORDER)) { it.artist }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.album }
                    .thenBy { it.albumId }
                    .then(ALBUM_ORDER),
            )

    val albums: List<LocalAlbumCard> =
        songs
            .groupBy { it.albumId }
            .map { (id, list) -> LocalAlbumCard(id, list.first().album, list.sortedWith(ALBUM_ORDER)) }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })

    val artists: List<LocalArtistCard> =
        songs
            .filter { it.artist != null }
            .groupBy { it.artist.orEmpty() }
            .map { (name, list) -> LocalArtistCard(name, list) }

    private companion object {
        val ALBUM_ORDER = compareBy<LocalSong> { if (it.track > 0) it.track else Int.MAX_VALUE }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.song.title }
    }
}

private fun LocalAudio.toSong(): LocalSong {
    // An untagged file goes by its name, most often "Artist - Title" or "01 - Title".
    val (named, name) =
        title
            .takeIf { artist == null }
            ?.split(" - ", limit = 2)
            ?.map { it.trim() }
            ?.takeIf { parts -> parts.size == 2 && parts.none { it.isEmpty() } }
            ?.let { (before, after) -> before.takeUnless { it.all(Char::isDigit) } to after }
            ?: (null to title)
    val artists = (artist ?: named).orEmpty().split(';').map { it.trim() }.filter { it.isNotEmpty() }
    val folder = path.substringBeforeLast('/').substringAfterLast('/')
    val seconds = (durationMs / 1000).toInt()
    return LocalSong(
        song =
            SongEntity(
                videoId = LOCAL_SONG + path,
                // A blank id, not null: the album's name is kept with it, for scrobbles and lyrics.
                albumId = "",
                albumName = album.takeUnless { artist == null && it == folder },
                artistName = artists,
                duration = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}",
                durationSeconds = seconds,
                isAvailable = true,
                isExplicit = false,
                likeStatus = "INDIFFERENT",
                thumbnails = cover,
                title = name,
                videoType = "",
                category = null,
                resultType = null,
            ),
        artist = artists.firstOrNull()?.primaryArtist(),
        album = album,
        albumId = albumId,
        track = track,
    )
}

/** "A feat. B" is filed under A, so an artist's guests don't split their songs. */
private fun String.primaryArtist(): String = split(FEATURING, limit = 2).first().trim().ifEmpty { this }

private val FEATURING = Regex(""" (?:feat\.|feat |ft\.|ft |featuring )""", RegexOption.IGNORE_CASE)
