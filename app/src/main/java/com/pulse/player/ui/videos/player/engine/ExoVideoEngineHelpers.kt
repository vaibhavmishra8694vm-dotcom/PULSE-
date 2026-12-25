package com.pulse.player.ui.videos.player.engine

import android.content.Context
import android.os.Build
import android.util.TypedValue
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import android.net.Uri
import com.pulse.player.domain.model.SubtitleStyleSettings
import com.pulse.player.domain.model.VideoAspectRatioMode
import com.pulse.player.domain.model.VideoDecoderMode
import com.pulse.player.domain.model.isNetworkStreamUri
import java.lang.ref.WeakReference
import kotlin.math.roundToInt

/**
 * Pure construction, view styling, track metadata, and state-mapping helpers for [ExoVideoEngine].
 */
@OptIn(UnstableApi::class)
internal object ExoVideoEngineHelpers {

    fun buildExoPlayer(
        appContext: Context,
        decoderMode: VideoDecoderMode,
        delayProcessor: AudioDelayProcessor
    ): ExoPlayer {
        val renderersFactory = object : DefaultRenderersFactory(appContext) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioOutputPlaybackParameters(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(delayProcessor))
                    .build()
            }
        }.apply {
            setEnableDecoderFallback(true)
            when (decoderMode) {
                VideoDecoderMode.HW -> {
                    setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
                    setMediaCodecSelector(MediaCodecSelector.DEFAULT)
                }

                VideoDecoderMode.SW -> {
                    setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
                    setMediaCodecSelector(SoftwarePreferredCodecSelector)
                }
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        return ExoPlayer.Builder(appContext, renderersFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setSeekParameters(SeekParameters.CLOSEST_SYNC)
            .build()
    }

    fun applyViewSettings(
        playerView: PlayerView,
        aspectRatioMode: VideoAspectRatioMode,
        isMirrored: Boolean,
        subtitleStyle: SubtitleStyleSettings,
        lastAppliedSubtitleStyle: SubtitleStyleSettings?,
        lastAppliedSubtitleViewRef: WeakReference<SubtitleView>?
    ): Pair<SubtitleStyleSettings?, WeakReference<SubtitleView>?> {
        val targetResizeMode = when (aspectRatioMode) {
            VideoAspectRatioMode.FIT,
            VideoAspectRatioMode.ORIGINAL -> AspectRatioFrameLayout.RESIZE_MODE_FIT

            VideoAspectRatioMode.FILL,
            VideoAspectRatioMode.RATIO_16_9,
            VideoAspectRatioMode.RATIO_4_3 -> AspectRatioFrameLayout.RESIZE_MODE_FILL

            VideoAspectRatioMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        }
        if (playerView.resizeMode != targetResizeMode) {
            playerView.resizeMode = targetResizeMode
        }

        // Horizontal mirror applied only to videoSurfaceView so subtitles stay readable
        val targetScaleX = if (isMirrored) -1f else 1f
        playerView.videoSurfaceView?.let { surface ->
            if (surface.scaleX != targetScaleX) {
                surface.scaleX = targetScaleX
            }
        }

        var updatedStyle = lastAppliedSubtitleStyle
        var updatedRef = lastAppliedSubtitleViewRef
        playerView.subtitleView?.let { sv ->
            if (lastAppliedSubtitleViewRef?.get() !== sv || lastAppliedSubtitleStyle != subtitleStyle) {
                val density = playerView.resources.displayMetrics.density
                val bottomPaddingPx = (subtitleStyle.bottomPaddingDp * density).roundToInt()
                sv.setStyle(
                    CaptionStyleCompat(
                        subtitleStyle.textColor.argb,
                        subtitleStyle.background.argb,
                        android.graphics.Color.TRANSPARENT,
                        CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                        android.graphics.Color.BLACK,
                        null
                    )
                )
                sv.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, subtitleStyle.textSizeSp)
                sv.setPadding(0, 0, 0, bottomPaddingPx)
                updatedStyle = subtitleStyle
                updatedRef = WeakReference(sv)
            }
        }
        return updatedStyle to updatedRef
    }

    fun extractMediaMetaFromTracks(
        tracks: Tracks,
        currentContainer: String?,
        currentCodec: String?
    ): Pair<String?, String?> {
        var container = currentContainer
        var codec = currentCodec
        for (group in tracks.groups) {
            if (!group.isSelected && container != null && codec != null) continue
            for (i in 0 until group.length) {
                if (!group.isTrackSelected(i) && codec != null) continue
                val format = group.getTrackFormat(i)
                if (container == null && !format.containerMimeType.isNullOrBlank()) {
                    container = format.containerMimeType
                }
                if (group.type == C.TRACK_TYPE_VIDEO) {
                    codec = format.codecs ?: format.sampleMimeType ?: codec
                } else if (codec == null && group.type == C.TRACK_TYPE_AUDIO) {
                    codec = format.codecs ?: format.sampleMimeType
                }
            }
        }
        return container to codec
    }

    suspend fun buildMediaItem(
        appContext: Context,
        uri: Uri,
        mediaId: String,
        extSubUri: Uri?,
        extSubVideoId: Long,
        subDelayMs: Long
    ): MediaItem {
        val builder = MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(uri)
        if (extSubUri != null) {
            val subConfig = ExoTrackHelper.buildExternalSubtitleConfiguration(
                context = appContext,
                videoId = extSubVideoId,
                subtitleUri = extSubUri,
                delayMs = subDelayMs
            )
            if (subConfig != null) {
                builder.setSubtitleConfigurations(listOf(subConfig))
            }
        }
        return builder.build()
    }

    fun buildPlaybackError(error: PlaybackException, currentMediaUri: Uri?): VideoEngineError {
        val isStream = isNetworkStreamUri(currentMediaUri?.toString())
        val fallbackReason = classifyExoPlaybackError(
            errorCode = error.errorCode,
            causeClassName = error.cause?.javaClass?.name,
            message = error.localizedMessage ?: error.errorCodeName,
            isNetworkStream = isStream
        )
        return VideoEngineError(
            message = error.localizedMessage ?: error.errorCodeName,
            errorCode = error.errorCode,
            cause = error,
            fallbackReason = fallbackReason
        )
    }

    fun mapExoState(state: Int): VideoPlaybackState = when (state) {
        Player.STATE_BUFFERING -> VideoPlaybackState.BUFFERING
        Player.STATE_READY -> VideoPlaybackState.READY
        Player.STATE_ENDED -> VideoPlaybackState.ENDED
        else -> VideoPlaybackState.IDLE
    }

    fun normalizeAudioSessionId(sessionId: Int): Int? =
        sessionId.takeIf { it > 0 && it != C.AUDIO_SESSION_ID_UNSET }

    private object SoftwarePreferredCodecSelector : MediaCodecSelector {
        override fun getDecoderInfos(
            mimeType: String,
            requiresSecureDecoder: Boolean,
            requiresTunnelingDecoder: Boolean
        ): MutableList<MediaCodecInfo> {
            val allCodecs = MediaCodecSelector.DEFAULT.getDecoderInfos(
                mimeType,
                requiresSecureDecoder,
                requiresTunnelingDecoder
            )
            if (allCodecs.size <= 1) return allCodecs.toMutableList()
            return allCodecs.sortedBy { codec ->
                if (isSoftwareCodec(codec)) 0 else 1
            }.toMutableList()
        }

        private fun isSoftwareCodec(codec: MediaCodecInfo): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && codec.softwareOnly) {
                return true
            }
            val lower = codec.name.lowercase()
            return lower.startsWith("c2.android.") ||
                lower.startsWith("omx.google.") ||
                lower.contains(".sw.")
        }
    }
}
