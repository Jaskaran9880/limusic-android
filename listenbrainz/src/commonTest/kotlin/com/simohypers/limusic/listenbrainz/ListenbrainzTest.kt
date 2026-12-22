package com.simohypers.limusic.listenbrainz

import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class ListenbrainzTest {
    private val song = ListenbrainzTrack("Ruelle", "Fire", "Album", "dQw4w9WgXcQ", 180_000)

    @Test
    fun aListenNamesTheTrackAndWhereItCameFrom() {
        val m = trackMetadata(song, "1.2.3")
        val info = m.getValue("additional_info").jsonObject
        assertEquals("Ruelle", m.getValue("artist_name").jsonPrimitive.content)
        assertEquals("Fire", m.getValue("track_name").jsonPrimitive.content)
        assertEquals("Album", m.getValue("release_name").jsonPrimitive.content)
        assertEquals(180_000, info.getValue("duration_ms").jsonPrimitive.long)
        assertEquals("music.youtube.com", info.getValue("music_service").jsonPrimitive.content)
        assertEquals("https://music.youtube.com/watch?v=dQw4w9WgXcQ", info.getValue("origin_url").jsonPrimitive.content)
    }

    @Test
    fun whatIsNotKnownIsLeftOut() {
        val m = trackMetadata(song.copy(album = "", durationMs = 0, videoId = "LOCAL:/music/song.mp3"), "1.2.3")
        assertFalse("release_name" in m)
        assertEquals(setOf("media_player", "submission_client", "submission_client_version"), m.getValue("additional_info").jsonObject.keys)
    }

    @Test
    fun aRefusedListenNamesWhatTheUserHasToFix() {
        // What ListenBrainz answers an unverified account, from desktop's test.
        val unverified = """{"code":401,"error":"The listens were rejected because your MetaBrainz account does not have a verified email address."}"""
        assertEquals(ListenbrainzProblem.EMAIL, problemOf(401, unverified))
        assertEquals(ListenbrainzProblem.REJECTED, problemOf(401, """{"code":401}"""))
        assertNull(problemOf(400, unverified))
        assertNull(problemOf(503, ""))
    }

    @Test
    fun onlyListenBrainzItselfCanCallATokenBad() {
        assertEquals(ListenbrainzAuth.Valid("eve"), readValidation(200, """{"code":200,"message":"Token valid.","valid":true,"user_name":"eve"}"""))
        assertEquals(ListenbrainzAuth.Invalid, readValidation(200, """{"code":200,"message":"Token invalid.","valid":false}"""))
        assertEquals(ListenbrainzAuth.Unreachable, readValidation(502, "<html>Bad gateway</html>"))
        assertEquals(ListenbrainzAuth.Unreachable, readValidation(200, "<html>Sign in to this Wi-Fi</html>"))
    }
}
