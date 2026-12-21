package com.simohypers.limusic.utils

import com.simohypers.limusic.domain.data.entities.SongEntity
import com.simohypers.limusic.domain.utils.toTrack
import com.simohypers.limusic.ui.screen.library.LibraryDynamicPlaylistType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LocalMusicTest {
    private fun file(
        title: String,
        artist: String? = null,
        album: String = "Music",
        albumId: Long = 1,
        track: Int = 0,
        seconds: Long = 200,
    ) = LocalAudio("/storage/emulated/0/Music/$title.mp3", title, artist, album, albumId, track, seconds * 1000, "content://cover/$title")

    private fun one(file: LocalAudio): SongEntity = LocalMusic(listOf(file)).songs.single().song

    @Test
    fun anUntaggedFileGoesByItsName() {
        one(file("Lay Bankz - Tell Ur Girlfriend")).let {
            assertEquals("Tell Ur Girlfriend", it.title)
            assertEquals(listOf("Lay Bankz"), it.artistName)
            assertNull(it.albumName, "the album is only its folder")
        }
        one(file("01 - Intro")).let {
            assertEquals("Intro", it.title)
            assertEquals(emptyList(), it.artistName, "a track number is no artist")
        }
        assertEquals("A - B", one(file("A - B", artist = "C")).title, "a tagged title stands")
    }

    @Test
    fun aGuestDoesNotSplitAnArtist() {
        val music =
            LocalMusic(
                listOf(
                    file("One", artist = "Drake feat. Rihanna"),
                    file("Two", artist = "Drake;Future"),
                    file("Three", artist = "Drake"),
                    file("Four", artist = "Daft Punk"),
                    file("Five"),
                ),
            )
        assertEquals(listOf("Daft Punk" to 1, "Drake" to 3), music.artists.map { it.name to it.songs.size })
        assertNull(music.songs.last().artist, "files that name nobody come last")
    }

    @Test
    fun clipsAreLeftOut() {
        val files = listOf(file("Ringtone", seconds = 3), file("Skit", track = 4, seconds = 12), file("Unread", seconds = 0), file("Song"))
        assertEquals(setOf("Skit", "Unread", "Song"), LocalMusic(files).songs.map { it.song.title }.toSet())
    }

    @Test
    fun anAlbumPlaysInDiscOrder() {
        val files = listOf(file("Bonus", "X", "LP"), file("C", "X", "LP", track = 2001), file("B", "X", "LP", track = 1002), file("A", "X feat. Y", "LP", track = 1001))
        val album = LocalMusic(files).albums.single()
        assertEquals(listOf("A", "B", "C", "Bonus"), album.songs.map { it.song.title })
        assertEquals(listOf("X"), album.artists)
    }

    @Test
    fun theTileTakesOneCoverPerAlbumAsTheFilesCame() {
        val files = listOf(file("Clip", albumId = 9, seconds = 3), file("New", albumId = 2), file("Same", albumId = 2), file("Old", albumId = 1))
        assertEquals(listOf("content://cover/New", "content://cover/Old"), LocalMusic(files).covers)
    }

    @Test
    fun aRowKeepsItsPlaceAsASong() {
        val song = one(file("Song", artist = "X", album = "LP"))
        assertEquals("LOCAL:/storage/emulated/0/Music/Song.mp3", song.videoId)
        assertEquals("LP", song.toTrack().album?.name)
        assertEquals("3:20", song.duration)
    }

    @Test
    fun aPageSurvivesItsRoute() {
        listOf(
            LibraryDynamicPlaylistType.Local,
            LibraryDynamicPlaylistType.LocalAlbum(-42, "What's 50/50? 100%: a & b_c"),
            LibraryDynamicPlaylistType.LocalArtist("AC/DC: 1_2"),
        ).forEach { assertEquals(it, LibraryDynamicPlaylistType.toType(it.toStringParams())) }
    }
}
