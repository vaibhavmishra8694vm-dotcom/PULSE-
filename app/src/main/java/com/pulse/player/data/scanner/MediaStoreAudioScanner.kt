package com.pulse.player.data.scanner

import android.content.ContentResolver
import android.content.ContentUris
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.pulse.player.domain.model.Song
import com.pulse.player.security.runCatchingCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

class MediaStoreAudioScanner(
    private val contentResolver: ContentResolver
) {
    companion object {
        const val MIN_DURATION_MS = 10_000L
        private val ALBUM_ART_BASE_URI: Uri by lazy {
            Uri.parse("content://media/external/audio/albumart")
        }

        fun getExternalMediaGeneration(context: android.content.Context): Long? {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching {
                    MediaStore.getGeneration(context, MediaStore.VOLUME_EXTERNAL)
                }.getOrNull()
            } else {
                null
            }
        }

        fun extractFolderPath(
            dataPath: String?,
            relativePath: String?
        ): String? {
            if (!dataPath.isNullOrBlank()) {
                val normalized = dataPath.trim().replace('\\', '/')
                val lastSlash = normalized.lastIndexOf('/')
                if (lastSlash > 0) {
                    return normalized.substring(0, lastSlash).trimEnd('/')
                }
            }
            if (!relativePath.isNullOrBlank()) {
                return relativePath.trim().replace('\\', '/').trimEnd('/')
            }
            return null
        }

        fun formatFolderDisplayName(folderPath: String): String {
            val trimmed = folderPath.trimEnd('/')
            val last = trimmed.substringAfterLast('/')
            return last.ifBlank { trimmed }
        }

        fun isFolderExcluded(
            folderPath: String?,
            excludedFolders: Set<String>
        ): Boolean {
            if (folderPath.isNullOrBlank() || excludedFolders.isEmpty()) return false
            val normFolder = folderPath.trim().replace('\\', '/').trimEnd('/').lowercase(Locale.ROOT)
            return excludedFolders.any { excluded ->
                val normExcl = excluded.trim().replace('\\', '/').trimEnd('/').lowercase(Locale.ROOT)
                normExcl.isNotEmpty() && (
                    normFolder == normExcl ||
                        normFolder.startsWith("$normExcl/")
                    )
            }
        }
    }

    /**
     * Queries MediaStore for all local audio files on the device:
     * - Excludes ringtones, notifications, and alarms
     * - Excludes audio clips shorter than [minDurationMs] (default 10s)
     * - Excludes any folder present in [excludedFolders]
     */
    suspend fun scanAudioFiles(
        minDurationMs: Long = MIN_DURATION_MS,
        excludedFolders: Set<String> = emptySet()
    ): List<Song> = withContext(Dispatchers.IO) {
        val effectiveMinDuration = minDurationMs.coerceAtLeast(1_000L)
        val collectionUri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val projectionList = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.ARTIST_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATE_MODIFIED,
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
        val selectionArgs = arrayOf(effectiveMinDuration.toString())
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        var scannedSongs: MutableList<Song> = mutableListOf()

        runCatchingCancellable {
            contentResolver.query(
                collectionUri,
                projectionList.toTypedArray(),
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                scannedSongs = ArrayList(cursor.count.coerceAtLeast(0))
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val artistIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST_ID)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val dateModifiedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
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

                if (isRingtone || isNotification || isAlarm || durationMs < effectiveMinDuration) {
                    continue
                }

                val dataPath = if (dataCol >= 0) cursor.getString(dataCol)?.trim() else null
                val relativePath = if (relativePathCol >= 0) cursor.getString(relativePathCol)?.trim() else null
                val folderPath = extractFolderPath(dataPath, relativePath)
                if (isFolderExcluded(folderPath, excludedFolders)) {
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
                val artistId = if (artistIdCol >= 0) cursor.getLong(artistIdCol) else 0L
                val dateAdded = cursor.getLong(dateAddedCol)
                val dateModified = if (dateModifiedCol >= 0) cursor.getLong(dateModifiedCol).coerceAtLeast(0L) else 0L
                val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                val mimeType = if (mimeTypeCol >= 0) cursor.getString(mimeTypeCol)?.trim() else null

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
                        filePath = resolvedPath,
                        albumId = albumId,
                        artistId = artistId,
                        folderPath = folderPath.orEmpty(),
                        dateModifiedSeconds = dateModified
                    )
                )
            }
            }
        }

        scannedSongs
    }

    /**
     * Scans all non-system audio folders on the device so the user can blacklist folders
     * like Call Recordings or WhatsApp Voice Notes in Settings.
     */
    suspend fun scanDeviceFolders(
        excludedFolders: Set<String>
    ): List<com.pulse.player.domain.model.DeviceFolder> = withContext(Dispatchers.IO) {
        val collectionUri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projectionList = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.IS_RINGTONE,
            MediaStore.Audio.Media.IS_NOTIFICATION,
            MediaStore.Audio.Media.IS_ALARM,
            @Suppress("DEPRECATION")
            MediaStore.Audio.Media.DATA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projectionList.add(MediaStore.Audio.Media.RELATIVE_PATH)
        }
        val selection = buildString {
            append("(${MediaStore.Audio.Media.IS_RINGTONE} = 0 OR ${MediaStore.Audio.Media.IS_RINGTONE} IS NULL)")
            append(" AND (${MediaStore.Audio.Media.IS_NOTIFICATION} = 0 OR ${MediaStore.Audio.Media.IS_NOTIFICATION} IS NULL)")
            append(" AND (${MediaStore.Audio.Media.IS_ALARM} = 0 OR ${MediaStore.Audio.Media.IS_ALARM} IS NULL)")
        }

        val folderCounts = LinkedHashMap<String, Int>()
        runCatchingCancellable {
            contentResolver.query(
                collectionUri,
                projectionList.toTypedArray(),
                selection,
                null,
                null
            )?.use { cursor ->
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val relativePathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val dataPath = if (dataCol >= 0) cursor.getString(dataCol)?.trim() else null
                    val relativePath = if (relativePathCol >= 0) cursor.getString(relativePathCol)?.trim() else null
                    val folderPath = extractFolderPath(dataPath, relativePath) ?: continue
                    folderCounts[folderPath] = (folderCounts[folderPath] ?: 0) + 1
                }
            }
        }

        // Also include any previously excluded folder even if it currently has 0 scanned items
        excludedFolders.forEach { folder ->
            val trimmed = folder.trim().trimEnd('/')
            if (trimmed.isNotEmpty() && !folderCounts.containsKey(trimmed)) {
                folderCounts[trimmed] = 0
            }
        }

        folderCounts.entries
            .map { (path, count) ->
                com.pulse.player.domain.model.DeviceFolder(
                    path = path,
                    displayName = formatFolderDisplayName(path),
                    trackCount = count,
                    isExcluded = isFolderExcluded(path, excludedFolders)
                )
            }
            .sortedBy { it.displayName.lowercase(Locale.ROOT) }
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
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                song
            } finally {
                runCatching { retriever.release() }
            }
        }
}
