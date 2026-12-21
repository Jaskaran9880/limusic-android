package com.simohypers.limusic.common

/**
 * A music file that was already on the phone plays under this prefix plus its path, as on the
 * computer. The id is a path: it never goes to YouTube, a room, a linked device or Discord.
 */
const val LOCAL_SONG = "LOCAL:"

fun String.isLocalSong(): Boolean = startsWith(LOCAL_SONG)
