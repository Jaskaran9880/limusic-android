package com.simohypers.limusic.data.repository

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SuccessorOnYouTubeTest {
    private val file = "LOCAL:/storage/emulated/0/Music/l.mp3"

    @Test
    fun theSongTheMovedOneLandsBefore() {
        val ids = listOf("a", "b", "c", "d")
        assertEquals("d", successorOnYouTube(ids, from = 0, to = 2))
        assertEquals("b", successorOnYouTube(ids, from = 3, to = 1))
        assertNull(successorOnYouTube(ids, from = 0, to = 3), "moved to the end")
    }

    @Test
    fun musicFilesFromThePhoneArePassedOver() {
        assertEquals("c", successorOnYouTube(listOf("a", "b", file, "c"), from = 0, to = 1))
        assertNull(successorOnYouTube(listOf("a", "b", file), from = 0, to = 1), "only a file follows")
        assertEquals("b", successorOnYouTube(listOf(file, "a", file, "b"), from = 1, to = 0), "never the moved song itself")
    }
}
