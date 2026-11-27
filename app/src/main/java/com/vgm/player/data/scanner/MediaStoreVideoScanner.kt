package com.vgm.player.data.scanner

import android.content.ContentResolver
import android.content.ContentUris
import android.os.Build
import android.provider.MediaStore
import com.vgm.player.domain.model.Video
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class MediaStoreVideoScanner(
    private val contentResolver: ContentResolver
) {

    @Suppress("DEPRECATION")
    suspend fun scanDeviceVideos(): List<Video> = withContext(Dispatchers.IO) {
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
                            filePath = filePath
                        )
                    )
                }
            }
        }

        videos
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
