package com.pulse.player.ui.videos.player.engine

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.pulse.player.domain.model.SubtitleDelayShifter
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.VideoAudioTrackOption
import com.pulse.player.domain.model.VideoSubtitleTrackOption
import com.pulse.player.security.BoundedFileReader
import com.pulse.player.security.UrlValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private val SUPPORTED_SUBTITLE_EXTENSIONS = listOf("srt", "vtt", "ass", "ssa")

/**
 * Engine-agnostic helper for locating companion subtitle files (.srt, .vtt, .ass, .ssa)
 * sitting alongside a video file.
 */
object SubtitleFileHelper {

    suspend fun findCompanionSubtitleUri(context: Context, video: Video): String? = withContext(Dispatchers.IO) {
        val baseName = video.displayName.substringBeforeLast('.', video.title).trim()
        if (baseName.isEmpty()) return@withContext null

        // 1. Direct sibling file check when filePath is readable
        video.filePath?.let { path ->
            runCatching {
                val parent = File(path).parentFile
                if (parent != null && parent.isDirectory) {
                    for (ext in SUPPORTED_SUBTITLE_EXTENSIONS) {
                        val candidate = File(parent, "$baseName.$ext")
                        if (
                            candidate.exists() &&
                            candidate.isFile &&
                            candidate.canRead() &&
                            candidate.length() <= BoundedFileReader.MAX_SUBTITLE_BYTES
                        ) {
                            return@withContext Uri.fromFile(candidate).toString()
                        }
                    }
                }
            }
        }

        // 2. MediaStore.Files lookup for companion subtitle with matching display name
        runCatching {
            val targetNames = SUPPORTED_SUBTITLE_EXTENSIONS.map { "$baseName.$it" }
            val placeholders = targetNames.joinToString(",") { "?" }
            val collection = MediaStore.Files.getContentUri("external")
            val projection = arrayOf(
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DISPLAY_NAME,
                MediaStore.Files.FileColumns.SIZE
            )
            context.contentResolver.query(
                collection,
                projection,
                "${MediaStore.Files.FileColumns.DISPLAY_NAME} IN ($placeholders)",
                targetNames.toTypedArray(),
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val sizeIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
                while (cursor.moveToNext()) {
                    val sizeBytes = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L
                    if (sizeBytes <= BoundedFileReader.MAX_SUBTITLE_BYTES) {
                        val id = cursor.getLong(idIdx)
                        return@withContext ContentUris.withAppendedId(collection, id).toString()
                    }
                }
            }
        }

        null
    }
}

/**
 * Media3 ExoPlayer track extraction, track selection override, and external subtitle configuration helpers
 * encapsulated inside the engine package for [ExoVideoEngine].
 */
internal object ExoTrackHelper {

    fun extractAudioTracks(tracks: Tracks): List<VideoAudioTrackOption> {
        val result = mutableListOf<VideoAudioTrackOption>()
        tracks.groups.forEachIndexed { groupIdx, group ->
            if (group.type == C.TRACK_TYPE_AUDIO) {
                for (trackIdx in 0 until group.length) {
                    val format = group.getTrackFormat(trackIdx)
                    val langCode = format.language?.takeIf { it.isNotBlank() && it != "und" }
                    val langName = langCode?.let { Locale.forLanguageTag(it).displayLanguage }
                        ?.takeIf { it.isNotBlank() }
                    val baseLabel = format.label?.takeIf { it.isNotBlank() }
                        ?: langName
                        ?: "Audio Track ${result.size + 1}"
                    val channelSuffix = when (format.channelCount) {
                        1 -> "Mono"
                        2 -> "Stereo"
                        6 -> "5.1"
                        8 -> "7.1"
                        else -> if (format.channelCount > 0) "${format.channelCount}ch" else ""
                    }
                    val label = if (channelSuffix.isNotEmpty() && !baseLabel.contains(channelSuffix, ignoreCase = true)) {
                        "$baseLabel ($channelSuffix)"
                    } else {
                        baseLabel
                    }
                    val key = "${groupIdx}_${trackIdx}_${format.id.orEmpty()}_${langCode.orEmpty()}"
                    result += VideoAudioTrackOption(
                        key = key,
                        label = label,
                        language = langCode,
                        channelCount = format.channelCount,
                        groupIndex = groupIdx,
                        trackIndex = trackIdx
                    )
                }
            }
        }
        return result
    }

    fun extractSubtitleTracks(tracks: Tracks): List<VideoSubtitleTrackOption> {
        val result = mutableListOf<VideoSubtitleTrackOption>()
        tracks.groups.forEachIndexed { groupIdx, group ->
            if (group.type == C.TRACK_TYPE_TEXT) {
                for (trackIdx in 0 until group.length) {
                    val format = group.getTrackFormat(trackIdx)
                    val isExternal = format.id?.startsWith("pulse_ext_sub") == true
                    val langCode = format.language?.takeIf { it.isNotBlank() && it != "und" }
                    val langName = langCode?.let { Locale.forLanguageTag(it).displayLanguage }
                        ?.takeIf { it.isNotBlank() }
                    val label = format.label?.takeIf { it.isNotBlank() }
                        ?: langName
                        ?: if (isExternal) "External Subtitle" else "Subtitle ${result.size + 1}"
                    val key = if (isExternal) {
                        "external"
                    } else {
                        "${groupIdx}_${trackIdx}_${format.id.orEmpty()}_${langCode.orEmpty()}"
                    }
                    result += VideoSubtitleTrackOption(
                        key = key,
                        label = label,
                        language = langCode,
                        groupIndex = groupIdx,
                        trackIndex = trackIdx,
                        isExternal = isExternal
                    )
                }
            }
        }
        return result
    }

    @OptIn(UnstableApi::class)
    fun applyAudioTrackSelection(
        player: ExoPlayer,
        selectedAudioKey: String?
    ) {
        val builder = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)

        if (!selectedAudioKey.isNullOrBlank()) {
            val options = extractAudioTracks(player.currentTracks)
            val match = options.firstOrNull { it.key == selectedAudioKey }
            if (match != null && match.groupIndex in player.currentTracks.groups.indices) {
                val trackGroup = player.currentTracks.groups[match.groupIndex].mediaTrackGroup
                builder.addOverride(TrackSelectionOverride(trackGroup, listOf(match.trackIndex)))
            }
        }
        val updated = builder.build()
        if (updated != player.trackSelectionParameters) {
            player.trackSelectionParameters = updated
        }
    }

    @OptIn(UnstableApi::class)
    fun applySubtitleTrackSelection(
        player: ExoPlayer,
        disabled: Boolean,
        selectedSubtitleKey: String?
    ) {
        val builder = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, disabled)

        if (!disabled && !selectedSubtitleKey.isNullOrBlank()) {
            val options = extractSubtitleTracks(player.currentTracks)
            val match = options.firstOrNull { it.key == selectedSubtitleKey }
                ?: if (selectedSubtitleKey == "external") options.firstOrNull { it.isExternal } else null
            if (match != null && match.groupIndex in player.currentTracks.groups.indices) {
                val trackGroup = player.currentTracks.groups[match.groupIndex].mediaTrackGroup
                builder.addOverride(TrackSelectionOverride(trackGroup, listOf(match.trackIndex)))
            }
        }
        val updated = builder.build()
        if (updated != player.trackSelectionParameters) {
            player.trackSelectionParameters = updated
        }
    }

    suspend fun buildExternalSubtitleConfiguration(
        context: Context,
        videoId: Long,
        subtitleUri: Uri,
        delayMs: Long
    ): MediaItem.SubtitleConfiguration? = withContext(Dispatchers.IO) {
        if (!UrlValidator.isLocalMediaUri(subtitleUri.toString())) {
            return@withContext null
        }
        runCatching {
            if (!isSubtitleWithinSizeLimit(context, subtitleUri)) {
                return@runCatching null
            }
            val displayName = resolveDisplayName(context, subtitleUri)
            val ext = displayName.substringAfterLast('.', "srt").lowercase(Locale.ROOT)
                .takeIf { it in SUPPORTED_SUBTITLE_EXTENSIONS } ?: "srt"
            val mimeType = mimeTypeForExtension(ext)

            val effectiveUri = if (delayMs != 0L) {
                val rawText = context.contentResolver.openInputStream(subtitleUri)?.use { stream ->
                    BoundedFileReader.readTextWithinLimit(
                        input = stream,
                        maxBytes = BoundedFileReader.MAX_SUBTITLE_BYTES,
                        charset = Charsets.UTF_8
                    )
                } ?: return@runCatching null

                val shiftedText = runCatching {
                    SubtitleDelayShifter.shiftSubtitleContent(rawText, ext, delayMs)
                }.getOrDefault(rawText)
                val cacheDir = File(context.cacheDir, "subtitles").apply { mkdirs() }
                val cacheFile = File(cacheDir, "sub_${videoId}_${delayMs}.$ext")
                cacheFile.writeText(shiftedText, Charsets.UTF_8)
                Uri.fromFile(cacheFile)
            } else {
                subtitleUri
            }

            MediaItem.SubtitleConfiguration.Builder(effectiveUri)
                .setId("pulse_ext_sub_$videoId")
                .setMimeType(mimeType)
                .setLabel(displayName.ifBlank { "External Subtitle" })
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
        }.getOrNull()
    }

    private fun isSubtitleWithinSizeLimit(context: Context, uri: Uri): Boolean {
        if ("file".equals(uri.scheme, ignoreCase = true)) {
            val file = uri.path?.let(::File) ?: return false
            return file.exists() && file.isFile && file.length() <= BoundedFileReader.MAX_SUBTITLE_BYTES
        }
        val declaredSize: Long = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.SIZE)
                if (c.moveToFirst() && idx >= 0 && !c.isNull(idx)) c.getLong(idx) else -1L
            } ?: -1L
        }.getOrDefault(-1L)
        if (declaredSize > BoundedFileReader.MAX_SUBTITLE_BYTES) {
            return false
        }
        if (declaredSize >= 0L) {
            return true
        }
        // Fallback: verify actual stream length when provider omits SIZE
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = stream.read(buf)
                    if (read == -1) break
                    total += read
                    if (total > BoundedFileReader.MAX_SUBTITLE_BYTES) return@use false
                }
                true
            } ?: false
        }.getOrDefault(false)
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        if (uri.scheme == "file") {
            return uri.lastPathSegment.orEmpty()
        }
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return c.getString(idx).orEmpty()
                }
            }
        }
        return uri.lastPathSegment.orEmpty()
    }

    private fun mimeTypeForExtension(ext: String): String = when (ext.lowercase(Locale.ROOT)) {
        "vtt" -> MimeTypes.TEXT_VTT
        "ass", "ssa" -> MimeTypes.TEXT_SSA
        else -> MimeTypes.APPLICATION_SUBRIP
    }
}
