package com.pulse.player.ui.videos.player.engine

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.pulse.player.domain.model.VideoDecoderMode
import com.pulse.player.security.runCatchingCancellable
import kotlinx.coroutines.CancellationException
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import java.io.FileNotFoundException
import kotlin.math.abs

/**
 * Pure media-opening, configuration, and seek-filtering helpers for [VlcVideoEngine].
 */
internal object VlcVideoEngineHelpers {

    data class OpenedMediaSource(
        val pfd: ParcelFileDescriptor?,
        val cachedSubtitleUri: Uri?
    )

    fun openMediaSourceOnIo(
        appContext: Context,
        uri: Uri,
        isNetworkStream: Boolean,
        extSubUri: Uri?,
        extSubVideoId: Long
    ): Result<OpenedMediaSource> = runCatchingCancellable {
        val pfd = when {
            isNetworkStream || "file".equals(uri.scheme, ignoreCase = true) -> null
            else -> appContext.contentResolver.openFileDescriptor(uri, "r")
                ?: throw FileNotFoundException("Cannot open video URI: $uri")
        }
        val cachedSubUri = extSubUri?.let {
            VlcMediaAndSubtitleHelper.copySubtitleToCacheUri(appContext, it, extSubVideoId)
        }
        OpenedMediaSource(pfd = pfd, cachedSubtitleUri = cachedSubUri)
    }

    fun createConfiguredVlcMedia(
        libVLC: LibVLC,
        uri: Uri,
        pfd: ParcelFileDescriptor?,
        isNetworkStream: Boolean,
        decoderMode: VideoDecoderMode,
        startPositionMs: Long
    ): Result<Media> {
        val media = try {
            when {
                pfd != null -> Media(libVLC, pfd.fileDescriptor)
                isNetworkStream -> Media(libVLC, uri)
                else -> Media(libVLC, uri.path ?: uri.toString())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            return Result.failure(t)
        }

        when (decoderMode) {
            VideoDecoderMode.HW -> media.setHWDecoderEnabled(true, false)
            VideoDecoderMode.SW -> media.setHWDecoderEnabled(false, true)
        }
        if (startPositionMs > 0L) {
            media.addOption(":start-time=${startPositionMs / 1000.0}")
        }
        media.addOption(":audio-time-stretch")
        return Result.success(media)
    }

    fun mapOpenFailureToReason(throwable: Throwable): EngineFallbackReason {
        return if (throwable is FileNotFoundException) {
            EngineFallbackReason.FILE_NOT_FOUND
        } else {
            EngineFallbackReason.OTHER_ERROR
        }
    }

    fun isStalePreSeekEvent(
        reportedPosMs: Long,
        hasPendingSeek: Boolean,
        pendingSeekTargetMs: Long,
        pendingSeekStartPosMs: Long
    ): Boolean {
        if (!hasPendingSeek || pendingSeekTargetMs < 0L) return false
        val seekDistance = abs(pendingSeekTargetMs - pendingSeekStartPosMs)
        if (seekDistance < 250L) return false
        val distToStart = abs(reportedPosMs - pendingSeekStartPosMs)
        val distToTarget = abs(reportedPosMs - pendingSeekTargetMs)
        return distToStart <= 300L && distToTarget > 1_200L && distToStart < distToTarget
    }

    fun shouldRestartForStartSeek(currentTimeMs: Long, pendingSeekTargetMs: Long): Boolean {
        return pendingSeekTargetMs > 0L && abs(currentTimeMs - pendingSeekTargetMs) > 750L
    }
}
