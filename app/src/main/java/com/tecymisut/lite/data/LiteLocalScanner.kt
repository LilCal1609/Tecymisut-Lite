package com.tecymisut.lite.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.tecymisut.lite.model.Track
import com.tecymisut.lite.model.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object LiteLocalScanner {
    suspend fun scanAudio(context: Context): List<Track> = withContext(Dispatchers.IO) {
        val out = mutableListOf<Track>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID,
        )
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Audio.Media.IS_MUSIC} != 0",
                null,
                "${MediaStore.Audio.Media.DATE_ADDED} DESC",
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val durIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val albIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val artBase = Uri.parse("content://media/external/audio/albumart")
                while (cursor.moveToNext()) {
                    val durMs = cursor.getLong(durIdx)
                    if (durMs < 15_000L) continue
                    val id = cursor.getLong(idIdx)
                    val title = cursor.getString(titleIdx)?.trim().orEmpty()
                    if (title.isEmpty()) continue
                    val artist = cursor.getString(artistIdx)?.trim().takeIf { !it.isNullOrBlank() && it != "<unknown>" } ?: "Nhạc trên máy"
                    val mediaUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    val albId = cursor.getLong(albIdx)
                    val artUri = if (albId > 0L) ContentUris.withAppendedId(artBase, albId).toString() else null
                    out.add(
                        Track(
                            id = "local:$id",
                            title = title,
                            artist = artist,
                            durationSec = (durMs / 1000L).toInt(),
                            thumbUrl = artUri,
                            source = TrackSource.LOCAL,
                            localUri = mediaUri.toString(),
                        )
                    )
                    if (out.size >= 400) break
                }
            }
        }
        out
    }
}
