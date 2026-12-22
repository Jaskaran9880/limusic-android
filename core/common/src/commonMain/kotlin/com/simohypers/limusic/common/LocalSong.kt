package com.simohypers.limusic.common

/**
 * A music file that was already on the phone plays under this prefix plus its path, as on the
 * computer. The id is a path: it never goes to YouTube, a room, a linked device or Discord.
 */
const val LOCAL_SONG = "LOCAL:"

fun String.isLocalSong(): Boolean = startsWith(LOCAL_SONG)

/** "A feat. B" is filed under A, so an artist's guests don't split their songs. */
fun String.primaryArtist(): String = split(FEATURING, limit = 2).first().trim().ifEmpty { this }

private val FEATURING = Regex(""" (?:feat\.|feat |ft\.|ft |featuring )""", RegexOption.IGNORE_CASE)
