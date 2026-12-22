package com.simohypers.limusic.viewModel

import com.eygraber.uri.Uri
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SongLinkTest {
    private fun idOf(link: String) = songLinkVideoId(Uri.parse(link))

    @Test
    fun songLinksGiveTheirVideo() {
        for (link in listOf(
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ&si=abc",
            "https://www.youtube.com/watch?list=PL123&v=dQw4w9WgXcQ",
            "https://youtu.be/dQw4w9WgXcQ?si=abc",
        )) {
            assertEquals("dQw4w9WgXcQ", idOf(link), link)
        }
    }

    // Null sends the link to the app itself, which opens the page or the import.
    @Test
    fun otherLinksGiveNothing() {
        for (link in listOf(
            "https://music.youtube.com/playlist?list=PL123",
            "https://youtu.be/playlist?list=PL123",
            "https://music.youtube.com/channel/UC123",
            "https://music.youtube.com/watch",
            "https://youtu.be/",
            "https://open.spotify.com/track/4PTG3Z6ehGkBFwjybzWkR8",
            "vnd.youtube:dQw4w9WgXcQ",
            "just some shared text",
        )) {
            assertNull(idOf(link), link)
        }
    }
}
