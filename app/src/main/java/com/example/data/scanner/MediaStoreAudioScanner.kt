package com.example.data.scanner

import android.content.ContentResolver
import android.content.ContentUris
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.example.domain.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaStoreAudioScanner(
    private val contentResolver: ContentResolver
) {
    companion object {
        const val MIN_DURATION_MS = 10_000L
        private val ALBUM_ART_BASE_URI: Uri = Uri.parse("content://media/external/audio/albumart")
    }

    /**
     * Queries MediaStore for all local audio files on the device:
     * - Excludes ringtones, notifications, and alarms
     * - Excludes audio clips shorter than 10 seconds (10,000 ms)
     * - Extracts title, artist, album, duration, album art URI, content URI, and file metadata
     */
    suspend fun scanAudioFiles(): List<Song> = withContext(Dispatchers.IO) {
        val collectionUri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val projectionList = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.IS_RINGTONE,
            MediaStore.Audio.Media.IS_NOTIFICATION,
            MediaStore.Audio.Media.IS_ALARM,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.MIME_TYPE,
            @Suppress("DEPRECATION")
            MediaStore.Audio.Media.DATA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projectionList.add(MediaStore.Audio.Media.RELATIVE_PATH)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            projectionList.add(MediaStore.Audio.Media.BITRATE)
        }

        val selection = buildString {
            append("(${MediaStore.Audio.Media.IS_RINGTONE} = 0 OR ${MediaStore.Audio.Media.IS_RINGTONE} IS NULL)")
            append(" AND (${MediaStore.Audio.Media.IS_NOTIFICATION} = 0 OR ${MediaStore.Audio.Media.IS_NOTIFICATION} IS NULL)")
            append(" AND (${MediaStore.Audio.Media.IS_ALARM} = 0 OR ${MediaStore.Audio.Media.IS_ALARM} IS NULL)")
            append(" AND ${MediaStore.Audio.Media.DURATION} >= ?")
        }
        val selectionArgs = arrayOf(MIN_DURATION_MS.toString())
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        val scannedSongs = mutableListOf<Song>()

        contentResolver.query(
            collectionUri,
            projectionList.toTypedArray(),
            selection,
            selectionArgs,
            sortOrder
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val isRingtoneCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.IS_RINGTONE)
            val isNotificationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.IS_NOTIFICATION)
            val isAlarmCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.IS_ALARM)
            val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
            val mimeTypeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
            @Suppress("DEPRECATION")
            val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
            val relativePathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
            } else {
                -1
            }
            val bitrateCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cursor.getColumnIndex(MediaStore.Audio.Media.BITRATE)
            } else {
                -1
            }

            while (cursor.moveToNext()) {
                val isRingtone = cursor.getInt(isRingtoneCol) != 0
                val isNotification = cursor.getInt(isNotificationCol) != 0
                val isAlarm = cursor.getInt(isAlarmCol) != 0
                val durationMs = cursor.getLong(durationCol)

                if (isRingtone || isNotification || isAlarm || durationMs < MIN_DURATION_MS) {
                    continue
                }

                val id = cursor.getLong(idCol)
                val rawDisplayName = cursor.getString(displayNameCol)?.trim()
                val rawTitle = cursor.getString(titleCol)?.trim()
                val title = when {
                    !rawTitle.isNullOrBlank() -> rawTitle
                    !rawDisplayName.isNullOrBlank() -> rawDisplayName.substringBeforeLast('.').trim()
                    else -> "Track #$id"
                }

                val rawArtist = cursor.getString(artistCol)?.trim()
                val artist = if (rawArtist.isNullOrBlank() || rawArtist.equals("<unknown>", ignoreCase = true)) {
                    "Unknown Artist"
                } else {
                    rawArtist
                }

                val rawAlbum = cursor.getString(albumCol)?.trim()
                val album = if (rawAlbum.isNullOrBlank() || rawAlbum.equals("<unknown>", ignoreCase = true)) {
                    "Unknown Album"
                } else {
                    rawAlbum
                }

                val albumId = cursor.getLong(albumIdCol)
                val dateAdded = cursor.getLong(dateAddedCol)
                val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                val mimeType = if (mimeTypeCol >= 0) cursor.getString(mimeTypeCol)?.trim() else null
                val dataPath = if (dataCol >= 0) cursor.getString(dataCol)?.trim() else null
                val relativePath = if (relativePathCol >= 0) cursor.getString(relativePathCol)?.trim() else null

                val resolvedPath = when {
                    !dataPath.isNullOrBlank() -> dataPath
                    !relativePath.isNullOrBlank() && !rawDisplayName.isNullOrBlank() -> "$relativePath$rawDisplayName"
                    !rawDisplayName.isNullOrBlank() -> rawDisplayName
                    else -> null
                }

                val bitrateBps = if (bitrateCol >= 0) {
                    cursor.getInt(bitrateCol).takeIf { it > 0 }
                } else {
                    null
                }

                val contentUri = ContentUris.withAppendedId(collectionUri, id).toString()
                val albumArtUri = if (albumId > 0L) {
                    ContentUris.withAppendedId(ALBUM_ART_BASE_URI, albumId).toString()
                } else {
                    null
                }

                scannedSongs.add(
                    Song(
                        id = id,
                        title = title,
                        artist = artist,
                        album = album,
                        durationMs = durationMs,
                        albumArtUri = albumArtUri,
                        contentUri = contentUri,
                        dateAddedSeconds = dateAdded,
                        sizeBytes = sizeBytes,
                        mimeType = mimeType,
                        bitrateBps = bitrateBps,
                        filePath = resolvedPath
                    )
                )
            }
        }

        scannedSongs
    }

    /**
     * Reads missing bitrate or mime type directly from the audio stream for Song Info dialog.
     */
    suspend fun enrichSongMetadata(context: android.content.Context, song: Song): Song =
        withContext(Dispatchers.IO) {
            if (song.bitrateBps != null && song.bitrateBps > 0 && !song.mimeType.isNullOrBlank()) {
                return@withContext song
            }
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(song.contentUri))
                val retrievedBitrate = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_BITRATE
                )?.toIntOrNull()?.takeIf { it > 0 }
                val retrievedMime = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_MIMETYPE
                )?.takeIf { it.isNotBlank() }

                song.copy(
                    bitrateBps = song.bitrateBps ?: retrievedBitrate,
                    mimeType = song.mimeType ?: retrievedMime
                )
            } catch (_: Exception) {
                song
            } finally {
                runCatching { retriever.release() }
            }
        }
}
