package com.pulse.player.ui.videos.player.engine

import android.content.Context
import com.pulse.player.domain.model.VideoDecoderMode

/**
 * Factory responsible for resolving and instantiating concrete [VideoEngine] implementations.
 * Keeps engine creation decoupled from UI composables so ExoPlayer and libVLC share one contract.
 */
object VideoEngineFactory {

    private val vlcClassAvailable: Boolean by lazy {
        runCatching { Class.forName("org.videolan.libvlc.LibVLC") }.isSuccess
    }

    fun isEngineAvailable(type: EngineType): Boolean = when (type) {
        EngineType.EXO -> true
        EngineType.VLC -> vlcClassAvailable
    }

    fun resolveType(
        preference: VideoEnginePreference,
        isVlcAvailable: Boolean = isEngineAvailable(EngineType.VLC)
    ): EngineType = resolveVideoEngineType(
        preference = preference,
        isVlcAvailable = isVlcAvailable
    )

    fun resolveForVideo(
        preference: VideoEnginePreference,
        displayName: String?,
        filePath: String?,
        contentUri: String?,
        rememberedEngine: EngineType? = null,
        isVlcAvailable: Boolean = isEngineAvailable(EngineType.VLC)
    ): EngineType = resolveInitialEngineForVideo(
        preference = preference,
        fileExtension = extractVideoExtension(displayName, filePath, contentUri),
        rememberedEngine = rememberedEngine,
        isVlcAvailable = isVlcAvailable,
        streamUrl = contentUri
    )

    fun create(
        context: Context,
        type: EngineType,
        initialDecoderMode: VideoDecoderMode = VideoDecoderMode.HW,
        initialAudioDelayMs: Long = 0L
    ): VideoEngine = when (type) {
        EngineType.EXO -> ExoVideoEngine(
            context = context,
            initialDecoderMode = initialDecoderMode,
            initialAudioDelayMs = initialAudioDelayMs
        )

        EngineType.VLC -> {
            if (isEngineAvailable(EngineType.VLC)) {
                VlcVideoEngine(
                    context = context,
                    initialDecoderMode = initialDecoderMode,
                    initialAudioDelayMs = initialAudioDelayMs
                )
            } else {
                ExoVideoEngine(
                    context = context,
                    initialDecoderMode = initialDecoderMode,
                    initialAudioDelayMs = initialAudioDelayMs
                )
            }
        }
    }
}
