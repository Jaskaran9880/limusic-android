package com.simohypers.limusic.expect

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.provider.MediaStore.Audio.Media
import com.simohypers.limusic.common.AudioFiles
import com.simohypers.limusic.logger.Logger
import com.simohypers.limusic.utils.LocalAudio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.mp.KoinPlatform.getKoin

@Suppress("DEPRECATION") // DATA: the player opens the file by its path.
private val COLUMNS =
    arrayOf(Media._ID, Media.DATA, Media.DISPLAY_NAME, Media.SIZE, Media.TITLE, Media.ARTIST, Media.ALBUM, Media.ALBUM_ID, Media.TRACK, Media.DURATION)

actual suspend fun readLocalAudio(): List<LocalAudio>? =
    withContext(Dispatchers.IO) {
        // By name and size: a document uri carries no path the media library knows. The provider may
        // have renamed the file ("song (1).opus"), which only the uri says.
        val own =
            AudioFiles.files.value.values.flatMapTo(HashSet()) { file ->
                listOf(file.name to file.bytes, Uri.decode(file.uri).substringAfterLast('/') to file.bytes)
            }
        runCatching {
            getKoin().get<Context>().contentResolver.query(Media.EXTERNAL_CONTENT_URI, COLUMNS, "${Media.IS_MUSIC} != 0", null, "${Media.DATE_ADDED} DESC")?.use { row ->
                buildList {
                    while (row.moveToNext()) {
                        val path = row.getString(1) ?: continue
                        val name = row.getString(2) ?: path.substringAfterLast('/')
                        if ((name to row.getLong(3)) in own) continue
                        add(
                            LocalAudio(
                                path = path,
                                title = row.getString(4) ?: name.substringBeforeLast('.'),
                                artist = row.getString(5)?.takeUnless { it.isBlank() || it == MediaStore.UNKNOWN_STRING },
                                album = row.getString(6)?.takeUnless { it.isBlank() || it == MediaStore.UNKNOWN_STRING } ?: path.substringBeforeLast('/').substringAfterLast('/'),
                                albumId = row.getLong(7),
                                track = row.getInt(8),
                                durationMs = row.getLong(9),
                                cover = ContentUris.withAppendedId(Media.EXTERNAL_CONTENT_URI, row.getLong(0)).toString() + "/albumart",
                            ),
                        )
                    }
                }
            }
        }.onFailure { Logger.w("LocalAudio", "Media library not read: $it") }.getOrNull()
    }

actual suspend fun hasLocalCover(cover: String): Boolean =
    withContext(Dispatchers.IO) {
        // Read, not only opened: a file with no art can still open, as an empty stream.
        runCatching { getKoin().get<Context>().contentResolver.openInputStream(Uri.parse(cover))?.use { it.read() >= 0 } }.getOrNull() == true
    }
