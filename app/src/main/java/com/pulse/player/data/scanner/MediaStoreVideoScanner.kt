package com.pulse.player.data.scanner

import android.content.ContentResolver
import android.content.ContentUris
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import com.pulse.player.domain.model.TrashedVideoItem
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.calculateTrashDaysLeft
import com.pulse.player.security.runCatchingCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Video file extensions scanned via MediaStore.Files in addition to MediaStore.Video
 * so containers indexed with generic MIME types (e.g. avi, mkv, flv, rmvb, ts, vob, webm, 3gp)
 * are never missed in the Videos tab.
 */
val EXTRA_VIDEO_FILE_EXTENSIONS: Set<String> = setOf(
    "avi", "wmv", "asf", "rm", "rmvb", "divx", "xvid",
    "mpg", "mpeg", "vob", "m2ts", "mts", "f4v", "ogv", "3g2", "flv",
    "mkv", "webm", "3gp", "ts"
)

fun hasSupportedExtraVideoExtension(nameOrPath: String?): Boolean {
    if (nameOrPath.isNullOrBlank()) return false
    val clean = nameOrPath.trim().substringAfterLast('/')
    val dotIdx = clean.lastIndexOf('.')
    if (dotIdx !in 1 until clean.lastIndex) return false
    val ext = clean.substring(dotIdx + 1).lowercase(Locale.ROOT)
    return ext in EXTRA_VIDEO_FILE_EXTENSIONS
}

/**
 * Merges primary (MediaStore.Video) and secondary (MediaStore.Files) scanned lists,
 * deduplicating by normalized file path (falling back to video ID when path is missing)
 * while preferring the richer primary MediaStore.Video record.
 */
fun mergeScannedVideos(
    primary: List<Video>,
    secondary: List<Video>
): List<Video> {
    if (secondary.isEmpty()) return primary
    if (primary.isEmpty()) return secondary

    val merged = ArrayList<Video>(primary.size + secondary.size)
    val seenPaths = HashSet<String>(primary.size * 2)
    val seenIds = HashSet<Long>(primary.size * 2)

    for (video in primary) {
        merged.add(video)
        seenIds.add(video.id)
        normalizeVideoPathKey(video)?.let { seenPaths.add(it) }
    }

    for (candidate in secondary) {
        val pathKey = normalizeVideoPathKey(candidate)
        if (candidate.id in seenIds) continue
        if (pathKey != null && pathKey in seenPaths) continue
        merged.add(candidate)
        seenIds.add(candidate.id)
        if (pathKey != null) seenPaths.add(pathKey)
    }

    return merged.sortedByDescending { it.dateAddedSeconds }
}

private fun normalizeVideoPathKey(video: Video): String? {
    val rawPath = video.filePath?.trim()?.takeIf { it.isNotBlank() }
    if (rawPath != null) {
        return rawPath.lowercase(Locale.ROOT)
    }
    val folder = video.folderPath.trim().trimEnd('/').lowercase(Locale.ROOT)
    val name = video.displayName.trim().lowercase(Locale.ROOT)
    return if (folder.isNotEmpty() && name.isNotEmpty()) "$folder/$name" else null
}

class MediaStoreVideoScanner(
    private val contentResolver: ContentResolver
) {

    @Suppress("DEPRECATION")
    suspend fun scanDeviceVideos(): List<Video> = withContext(Dispatchers.IO) {
        val primaryVideos = scanMediaStoreVideoCollection()
        val extraFileVideos = scanMediaStoreFilesCollection()
        mergeScannedVideos(primaryVideos, extraFileVideos)
    }

    /**
     * Queries MediaStore for videos currently in system Trash (Android 11 / API 30+ only).
     */
    suspend fun scanTrashedVideos(
        nowEpochSeconds: Long = System.currentTimeMillis() / 1000L
    ): List<TrashedVideoItem> = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return@withContext emptyList()
        }
        val items = mutableListOf<TrashedVideoItem>()
        val collectionUri = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DURATION,
            MediaStore.MediaColumns.DATE_EXPIRES,
            MediaStore.Video.Media.DATE_MODIFIED
        )
        val queryArgs = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
            putStringArray(
                ContentResolver.QUERY_ARG_SORT_COLUMNS,
                arrayOf(MediaStore.Video.Media.DATE_MODIFIED)
            )
            putInt(
                ContentResolver.QUERY_ARG_SORT_DIRECTION,
                ContentResolver.QUERY_SORT_DIRECTION_DESCENDING
            )
        }

        runCatchingCancellable {
            contentResolver.query(
                collectionUri,
                projection,
                queryArgs,
                null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Video.Media.TITLE)
                val displayNameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                val durationCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val expiresCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_EXPIRES)
                val modifiedCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val displayName = if (displayNameCol >= 0) {
                        cursor.getString(displayNameCol).orEmpty().trim()
                    } else {
                        ""
                    }
                    val rawTitle = if (titleCol >= 0) {
                        cursor.getString(titleCol).orEmpty().trim()
                    } else {
                        ""
                    }
                    val fallbackTitle = displayName.substringBeforeLast('.').ifBlank { displayName }
                    val title = rawTitle.ifBlank { fallbackTitle }.ifBlank { "Untitled Video" }
                    val safeDisplayName = displayName.ifBlank { title }
                    val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                    val durationMs = if (durationCol >= 0) cursor.getLong(durationCol).coerceAtLeast(0L) else 0L
                    val dateExpires = if (expiresCol >= 0 && !cursor.isNull(expiresCol)) {
                        cursor.getLong(expiresCol).takeIf { it > 0L }
                    } else {
                        null
                    }
                    val dateModified = if (modifiedCol >= 0 && !cursor.isNull(modifiedCol)) {
                        cursor.getLong(modifiedCol).takeIf { it > 0L }
                    } else {
                        null
                    }
                    val daysLeft = calculateTrashDaysLeft(
                        dateExpiresSeconds = dateExpires,
                        dateModifiedSeconds = dateModified,
                        nowEpochSeconds = nowEpochSeconds
                    )
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        id
                    ).toString()

                    items.add(
                        TrashedVideoItem(
                            id = id,
                            title = title,
                            displayName = safeDisplayName,
                            sizeBytes = sizeBytes,
                            durationMs = durationMs,
                            contentUri = contentUri,
                            dateExpiresSeconds = dateExpires,
                            dateModifiedSeconds = dateModified,
                            daysLeft = daysLeft
                        )
                    )
                }
            }
        }
        items
    }

    @Suppress("DEPRECATION")
    private fun scanMediaStoreVideoCollection(): List<Video> {
        val videos = mutableListOf<Video>()

        val collectionUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projectionList = mutableListOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DATA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projectionList.add(MediaStore.Video.Media.RELATIVE_PATH)
        }

        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

        runCatching {
            contentResolver.query(
                collectionUri,
                projectionList.toTypedArray(),
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Video.Media.TITLE)
                val displayNameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val durationCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                val widthCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                val bucketCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val dateAddedCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
                val dateModifiedCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
                val mimeTypeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                val relativePathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val displayName = if (displayNameCol >= 0) {
                        cursor.getString(displayNameCol).orEmpty().trim()
                    } else {
                        ""
                    }
                    val rawTitle = if (titleCol >= 0) {
                        cursor.getString(titleCol).orEmpty().trim()
                    } else {
                        ""
                    }
                    val fallbackTitle = displayName.substringBeforeLast('.').ifBlank { displayName }
                    val title = rawTitle.ifBlank { fallbackTitle }.ifBlank { "Untitled Video" }
                    val safeDisplayName = displayName.ifBlank { title }

                    val durationMs = if (durationCol >= 0) cursor.getLong(durationCol).coerceAtLeast(0L) else 0L
                    val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                    val width = if (widthCol >= 0) cursor.getInt(widthCol).coerceAtLeast(0) else 0
                    val height = if (heightCol >= 0) cursor.getInt(heightCol).coerceAtLeast(0) else 0
                    val dateAdded = if (dateAddedCol >= 0) cursor.getLong(dateAddedCol).coerceAtLeast(0L) else 0L
                    val dateModified = if (dateModifiedCol >= 0) cursor.getLong(dateModifiedCol).coerceAtLeast(0L) else 0L
                    val mimeType = if (mimeTypeCol >= 0) cursor.getString(mimeTypeCol)?.takeIf { it.isNotBlank() } else null
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol)?.takeIf { it.isNotBlank() } else null
                    val relativePath = if (relativePathCol >= 0) cursor.getString(relativePathCol)?.trim() else null

                    val resolvedFolderPath = resolveFolderPath(relativePath = relativePath, filePath = filePath)
                    val rawBucket = if (bucketCol >= 0) cursor.getString(bucketCol)?.trim().orEmpty() else ""
                    val resolvedFolderName = rawBucket.ifBlank {
                        resolvedFolderPath.trimEnd('/').substringAfterLast('/').ifBlank { "Internal Storage" }
                    }

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        id
                    ).toString()

                    videos.add(
                        Video(
                            id = id,
                            title = title,
                            displayName = safeDisplayName,
                            durationMs = durationMs,
                            sizeBytes = sizeBytes,
                            width = width,
                            height = height,
                            folderName = resolvedFolderName,
                            folderPath = resolvedFolderPath,
                            dateAddedSeconds = dateAdded,
                            contentUri = contentUri,
                            mimeType = mimeType,
                            filePath = filePath,
                            dateModifiedSeconds = dateModified
                        )
                    )
                }
            }
        }

        return videos
    }

    @Suppress("DEPRECATION")
    private fun scanMediaStoreFilesCollection(): List<Video> {
        val videos = mutableListOf<Video>()
        val filesUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Files.getContentUri("external")
        }

        val projectionList = mutableListOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.TITLE,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATE_ADDED,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.DATA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projectionList.add(MediaStore.MediaColumns.DURATION)
            projectionList.add(MediaStore.MediaColumns.WIDTH)
            projectionList.add(MediaStore.MediaColumns.HEIGHT)
            projectionList.add(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            projectionList.add(MediaStore.MediaColumns.RELATIVE_PATH)
        }

        val extList = EXTRA_VIDEO_FILE_EXTENSIONS.toList()
        val likeClauses = extList.joinToString(" OR ") {
            "LOWER(${MediaStore.Files.FileColumns.DISPLAY_NAME}) LIKE ? OR LOWER(${MediaStore.Files.FileColumns.DATA}) LIKE ?"
        }
        val selection = "(${MediaStore.Files.FileColumns.SIZE} > 0) AND ($likeClauses)"
        val selectionArgs = extList.flatMap { ext -> listOf("%.$ext", "%.$ext") }.toTypedArray()
        val sortOrder = "${MediaStore.Files.FileColumns.DATE_ADDED} DESC"

        runCatching {
            val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val queryArgs = Bundle().apply {
                    putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                    putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs)
                    putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, sortOrder)
                    putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_EXCLUDE)
                }
                contentResolver.query(
                    filesUri,
                    projectionList.toTypedArray(),
                    queryArgs,
                    null
                )
            } else {
                contentResolver.query(
                    filesUri,
                    projectionList.toTypedArray(),
                    selection,
                    selectionArgs,
                    sortOrder
                )
            }
            cursor?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.TITLE)
                val displayNameCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val durationCol = cursor.getColumnIndex(MediaStore.MediaColumns.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
                val widthCol = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
                val bucketCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                val dateAddedCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATE_ADDED)
                val dateModifiedCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATE_MODIFIED)
                val mimeTypeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)
                val dataCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                val relativePathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val displayName = if (displayNameCol >= 0) {
                        cursor.getString(displayNameCol).orEmpty().trim()
                    } else {
                        ""
                    }
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol)?.takeIf { it.isNotBlank() } else null

                    if (!hasSupportedExtraVideoExtension(displayName) && !hasSupportedExtraVideoExtension(filePath)) {
                        continue
                    }

                    val id = cursor.getLong(idCol)
                    val rawTitle = if (titleCol >= 0) cursor.getString(titleCol).orEmpty().trim() else ""
                    val resolvedName = displayName.ifBlank { filePath?.substringAfterLast('/').orEmpty() }
                    val fallbackTitle = resolvedName.substringBeforeLast('.').ifBlank { resolvedName }
                    val title = rawTitle.ifBlank { fallbackTitle }.ifBlank { "Untitled Video" }
                    val safeDisplayName = resolvedName.ifBlank { title }

                    val durationMs = if (durationCol >= 0) cursor.getLong(durationCol).coerceAtLeast(0L) else 0L
                    val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                    val width = if (widthCol >= 0) cursor.getInt(widthCol).coerceAtLeast(0) else 0
                    val height = if (heightCol >= 0) cursor.getInt(heightCol).coerceAtLeast(0) else 0
                    val dateAdded = if (dateAddedCol >= 0) cursor.getLong(dateAddedCol).coerceAtLeast(0L) else 0L
                    val dateModified = if (dateModifiedCol >= 0) cursor.getLong(dateModifiedCol).coerceAtLeast(0L) else 0L
                    val mimeType = if (mimeTypeCol >= 0) cursor.getString(mimeTypeCol)?.takeIf { it.isNotBlank() } else null
                    val relativePath = if (relativePathCol >= 0) cursor.getString(relativePathCol)?.trim() else null

                    val resolvedFolderPath = resolveFolderPath(relativePath = relativePath, filePath = filePath)
                    val rawBucket = if (bucketCol >= 0) cursor.getString(bucketCol)?.trim().orEmpty() else ""
                    val resolvedFolderName = rawBucket.ifBlank {
                        resolvedFolderPath.trimEnd('/').substringAfterLast('/').ifBlank { "Internal Storage" }
                    }

                    val contentUri = ContentUris.withAppendedId(filesUri, id).toString()

                    videos.add(
                        Video(
                            id = id,
                            title = title,
                            displayName = safeDisplayName,
                            durationMs = durationMs,
                            sizeBytes = sizeBytes,
                            width = width,
                            height = height,
                            folderName = resolvedFolderName,
                            folderPath = resolvedFolderPath,
                            dateAddedSeconds = dateAdded,
                            contentUri = contentUri,
                            mimeType = mimeType,
                            filePath = filePath,
                            dateModifiedSeconds = dateModified
                        )
                    )
                }
            }
        }

        return videos
    }

    private fun resolveFolderPath(relativePath: String?, filePath: String?): String {
        val cleanedRelative = relativePath?.trim()?.trimEnd('/')
        if (!cleanedRelative.isNullOrBlank()) {
            return cleanedRelative
        }
        if (!filePath.isNullOrBlank()) {
            val parent = runCatching { File(filePath).parent }.getOrNull()
            if (!parent.isNullOrBlank()) {
                return parent.trimEnd('/')
            }
        }
        return "Internal Storage"
    }
}
