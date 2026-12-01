package com.vgm.player.ui.videos.player.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import com.vgm.player.domain.model.SubtitleBackgroundOption
import com.vgm.player.domain.model.SubtitleStyleSettings
import com.vgm.player.domain.model.VideoAspectRatioMode
import com.vgm.player.domain.model.VideoAudioTrackOption
import com.vgm.player.domain.model.VideoSubtitleTrackOption
import com.vgm.player.security.BoundedFileReader
import com.vgm.player.security.UrlValidator
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Helper functions for [VlcVideoEngine]: LibVLC construction, bounded external subtitle caching,
 * track extraction & selection, equalizer mapping, aspect ratio, and TextureView mirroring.
 */
internal object VlcMediaAndSubtitleHelper {

    fun buildLibVlc(appContext: Context, style: SubtitleStyleSettings): LibVLC {
        val bgOpacity = when (style.background) {
            SubtitleBackgroundOption.SEMI_TRANSPARENT -> 140
            SubtitleBackgroundOption.SOLID_BLACK -> 255
            SubtitleBackgroundOption.NONE -> 0
        }
        val textColorRgb = style.textColor.argb and 0x00FFFFFF
        val options = arrayListOf(
            "--no-metadata-network-access",
            "--no-sub-autodetect-file",
            "--no-playlist-autostart",
            "--no-auto-preparse",
            "--audio-time-stretch",
            "--freetype-fontsize=${style.textSizeSp.roundToInt().coerceIn(12, 36)}",
            "--freetype-color=$textColorRgb",
            "--freetype-background-opacity=$bgOpacity",
            "--freetype-background-color=0",
            "--sub-margin=${style.bottomPaddingDp.coerceIn(8, 120)}"
        )
        return LibVLC(appContext, options)
    }

    fun copySubtitleToCacheUri(appContext: Context, uri: Uri, videoId: Long): Uri? {
        if (!UrlValidator.isLocalMediaUri(uri.toString())) {
            return null
        }
        if ("file".equals(uri.scheme, ignoreCase = true)) {
            val filePath = uri.path ?: return null
            val localFile = File(filePath)
            if (!localFile.exists() || !localFile.isFile || localFile.length() > BoundedFileReader.MAX_SUBTITLE_BYTES) {
                return null
            }
            return uri
        }
        return runCatching {
            val ext = resolveSubtitleExtension(appContext, uri)
            val cacheDir = File(appContext.cacheDir, "vlc_subtitles").apply { mkdirs() }
            val outFile = File(cacheDir, "sub_${videoId}_${System.currentTimeMillis()}.$ext")
            val copied = appContext.contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output ->
                    BoundedFileReader.copyStreamWithinLimit(
                        input = input,
                        output = output,
                        maxBytes = BoundedFileReader.MAX_SUBTITLE_BYTES
                    )
                }
            } ?: false
            if (!copied) {
                runCatching { outFile.delete() }
                return null
            }
            Uri.fromFile(outFile)
        }.getOrNull()
    }

    private fun resolveSubtitleExtension(appContext: Context, uri: Uri): String {
        val displayName = runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        val rawName = displayName ?: uri.lastPathSegment.orEmpty()
        val ext = rawName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when (ext) {
            "srt", "vtt", "ass", "ssa", "sub" -> ext
            else -> "srt"
        }
    }

    fun extractAudioTracks(mediaPlayer: MediaPlayer): List<VideoAudioTrackOption> {
        val rawAudio = runCatching { mediaPlayer.audioTracks }.getOrNull().orEmpty()
        return rawAudio
            .filter { it.id >= 0 }
            .mapIndexed { idx, desc ->
                VideoAudioTrackOption(
                    key = desc.id.toString(),
                    label = desc.name?.takeIf { it.isNotBlank() } ?: "Audio Track ${idx + 1}",
                    language = null,
                    channelCount = 0,
                    groupIndex = idx,
                    trackIndex = desc.id
                )
            }
    }

    fun extractSubtitleTracks(mediaPlayer: MediaPlayer): List<VideoSubtitleTrackOption> {
        val rawSubs = runCatching { mediaPlayer.spuTracks }.getOrNull().orEmpty()
        return rawSubs
            .filter { it.id >= 0 }
            .mapIndexed { idx, desc ->
                VideoSubtitleTrackOption(
                    key = desc.id.toString(),
                    label = desc.name?.takeIf { it.isNotBlank() } ?: "Subtitle ${idx + 1}",
                    language = null,
                    groupIndex = idx,
                    trackIndex = desc.id,
                    isExternal = desc.name?.contains("external", ignoreCase = true) == true
                )
            }
    }

    fun applySelectedAudioTrack(
        mediaPlayer: MediaPlayer,
        selectedAudioKey: String?,
        available: List<VideoAudioTrackOption>
    ) {
        val key = selectedAudioKey ?: return
        val id = key.toIntOrNull() ?: return
        if (available.isEmpty() || available.any { it.trackIndex == id }) {
            if (runCatching { mediaPlayer.audioTrack }.getOrDefault(-1) != id) {
                runCatching { mediaPlayer.audioTrack = id }
            }
        }
    }

    fun applySelectedSubtitleTrack(
        mediaPlayer: MediaPlayer,
        subtitleDisabled: Boolean,
        selectedSubtitleKey: String?,
        available: List<VideoSubtitleTrackOption>
    ) {
        if (subtitleDisabled) {
            if (runCatching { mediaPlayer.spuTrack }.getOrDefault(-1) != -1) {
                runCatching { mediaPlayer.spuTrack = -1 }
            }
            return
        }
        val key = selectedSubtitleKey ?: return
        val targetId = if (key == "external") {
            available.lastOrNull()?.trackIndex
        } else {
            key.toIntOrNull()
        } ?: return

        if (available.isEmpty() || available.any { it.trackIndex == targetId }) {
            if (runCatching { mediaPlayer.spuTrack }.getOrDefault(-1) != targetId) {
                runCatching { mediaPlayer.spuTrack = targetId }
            }
        }
    }

    fun applyEffectiveVolume(
        mediaPlayer: MediaPlayer,
        isMuted: Boolean,
        isDucked: Boolean,
        volume: Float
    ) {
        val targetPct = when {
            isMuted -> 0
            isDucked -> (volume * 25f).roundToInt().coerceIn(0, 100)
            else -> (volume * 100f).roundToInt().coerceIn(0, 100)
        }
        runCatching { mediaPlayer.volume = targetPct }
    }

    fun applyAspectRatio(mediaPlayer: MediaPlayer, mode: VideoAspectRatioMode) {
        val scaleType = when (mode) {
            VideoAspectRatioMode.FIT -> MediaPlayer.ScaleType.SURFACE_BEST_FIT
            VideoAspectRatioMode.FILL -> MediaPlayer.ScaleType.SURFACE_FILL
            VideoAspectRatioMode.ZOOM -> MediaPlayer.ScaleType.SURFACE_FIT_SCREEN
            VideoAspectRatioMode.RATIO_16_9 -> MediaPlayer.ScaleType.SURFACE_16_9
            VideoAspectRatioMode.RATIO_4_3 -> MediaPlayer.ScaleType.SURFACE_4_3
            VideoAspectRatioMode.ORIGINAL -> MediaPlayer.ScaleType.SURFACE_ORIGINAL
        }
        runCatching { mediaPlayer.videoScale = scaleType }
    }

    fun applyEqualizer(
        mediaPlayer: MediaPlayer,
        enabled: Boolean,
        bandsMb: List<Int>,
        bassBoostStrength: Int
    ) {
        if (!enabled) {
            runCatching { mediaPlayer.setEqualizer(null) }
            return
        }
        runCatching {
            val vlcEq = MediaPlayer.Equalizer.create()
            val bandCount = MediaPlayer.Equalizer.getBandCount()
            // Map VGM's 5 bands (60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz in millibels) + bassBoost (0..1000)
            // onto VLC's 10 bands (60, 170, 310, 600, 1k, 3k, 6k, 12k, 14k, 16k in dB [-20..20])
            val bassBoostDb = (bassBoostStrength.coerceIn(0, 1000) / 1000f) * 6.0f
            val fiveBandsDb = List(5) { idx ->
                val mb = bandsMb.getOrElse(idx) { 0 }
                (mb / 100f).coerceIn(-15f, 15f)
            }
            val tenBandValues = floatArrayOf(
                (fiveBandsDb[0] + bassBoostDb).coerceIn(-20f, 20f),
                (fiveBandsDb[0] * 0.5f + fiveBandsDb[1] * 0.5f + bassBoostDb * 0.6f).coerceIn(-20f, 20f),
                fiveBandsDb[1],
                (fiveBandsDb[1] * 0.5f + fiveBandsDb[2] * 0.5f).coerceIn(-20f, 20f),
                fiveBandsDb[2],
                fiveBandsDb[3],
                (fiveBandsDb[3] * 0.7f + fiveBandsDb[4] * 0.3f).coerceIn(-20f, 20f),
                (fiveBandsDb[3] * 0.3f + fiveBandsDb[4] * 0.7f).coerceIn(-20f, 20f),
                fiveBandsDb[4],
                fiveBandsDb[4]
            )
            vlcEq.preAmp = 0f
            for (i in 0 until minOf(bandCount, tenBandValues.size)) {
                vlcEq.setAmp(i, tenBandValues[i])
            }
            mediaPlayer.setEqualizer(vlcEq)
        }
    }

    fun applyMirrorToLayout(layout: VLCVideoLayout, mirrored: Boolean) {
        val targetScaleX = if (mirrored) -1f else 1f
        val videoTexture = findFirstTextureView(layout)
        if (videoTexture != null) {
            if (videoTexture.scaleX != targetScaleX) {
                videoTexture.scaleX = targetScaleX
            }
            if (layout.scaleX != 1f) {
                layout.scaleX = 1f
            }
        } else if (layout.scaleX != targetScaleX) {
            layout.scaleX = targetScaleX
        }
    }

    private fun findFirstTextureView(root: View): TextureView? {
        if (root is TextureView) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                val found = findFirstTextureView(root.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }
}
