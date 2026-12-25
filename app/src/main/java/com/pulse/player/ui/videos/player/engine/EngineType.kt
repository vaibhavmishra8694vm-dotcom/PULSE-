package com.pulse.player.ui.videos.player.engine

import com.pulse.player.domain.model.isVlcPreferredStreamUrl
import java.util.Locale

/**
 * Concrete video playback engine implementations supported by the player architecture.
 */
enum class EngineType(val key: String) {
    EXO("exo"),
    VLC("vlc");

    fun other(): EngineType = when (this) {
        EXO -> VLC
        VLC -> EXO
    }

    companion object {
        fun fromKey(raw: String?): EngineType? =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) }
    }
}

/**
 * User-configurable playback engine preference persisted in DataStore.
 * - [AUTO] automatically picks ExoPlayer or VLC by extension / remembered engine and falls back safely.
 * - [EXO] explicitly forces Media3 ExoPlayer only.
 * - [VLC] explicitly forces libVLC only (safely falls back to ExoPlayer only if libVLC is unavailable).
 */
enum class VideoEnginePreference(val key: String) {
    AUTO("auto"),
    EXO("exo"),
    VLC("vlc");

    companion object {
        fun fromKey(raw: String?): VideoEnginePreference =
            entries.firstOrNull { it.key == raw } ?: AUTO
    }
}

/**
 * Reasons why an engine failure or track inspection may recommend automatic fallback to VLC.
 */
enum class EngineFallbackReason(val allowsFallback: Boolean) {
    UNSUPPORTED_CONTAINER_OR_CODEC(true),
    UNSUPPORTED_VIDEO_TRACK(true),
    UNSUPPORTED_AUDIO_TRACK(true),
    UNSEEKABLE_OR_UNKNOWN_DURATION(true),
    NETWORK_STREAM_ERROR(true),
    FILE_NOT_FOUND(false),
    OTHER_ERROR(false)
}

/**
 * File extensions routed directly to VLC when Playback engine is set to [VideoEnginePreference.AUTO].
 */
val VLC_PREFERRED_EXTENSIONS: Set<String> = setOf(
    "avi", "wmv", "asf", "rm", "rmvb", "divx", "xvid",
    "mpg", "mpeg", "vob", "m2ts", "mts", "f4v", "ogv", "3g2", "flv"
)

/**
 * Extracts a lowercase file extension (without leading dot) from displayName, filePath, or URI.
 */
fun extractVideoExtension(
    displayName: String?,
    filePath: String? = null,
    contentUri: String? = null
): String? {
    val candidates = listOfNotNull(displayName, filePath, contentUri)
    for (candidate in candidates) {
        val clean = candidate.substringBefore('?').substringBefore('#').trim()
        val fileName = clean.substringAfterLast('/')
        val dotIndex = fileName.lastIndexOf('.')
        if (dotIndex in 1 until fileName.lastIndex) {
            val ext = fileName.substring(dotIndex + 1).lowercase(Locale.ROOT)
            if (ext.all { it.isLetterOrDigit() } && ext.length in 2..6) {
                return ext
            }
        }
    }
    return null
}

/**
 * Resolves the concrete [EngineType] to instantiate for a global [VideoEnginePreference].
 */
fun resolveVideoEngineType(
    preference: VideoEnginePreference,
    isVlcAvailable: Boolean = true
): EngineType = when (preference) {
    VideoEnginePreference.AUTO -> EngineType.EXO
    VideoEnginePreference.EXO -> EngineType.EXO
    VideoEnginePreference.VLC -> if (isVlcAvailable) EngineType.VLC else EngineType.EXO
}

/**
 * Resolves which engine should initially open a specific video.
 *
 * Rules:
 * - Any non-HTTPS remote stream (`http`, `rtsp`, `rtmp`, `rtmps`, `mms`, `mmsh`) MUST route to
 *   [EngineType.VLC] when VLC is available, regardless of preference or remembered engine.
 * - [VideoEnginePreference.EXO]: [EngineType.EXO] for local files and `https://` streams.
 * - [VideoEnginePreference.VLC]: [EngineType.VLC] if available, else [EngineType.EXO].
 * - [VideoEnginePreference.AUTO]:
 *   1. If a [rememberedEngine] previously worked for this video, reuse it (respecting availability).
 *   2. Else if [fileExtension] is in [VLC_PREFERRED_EXTENSIONS], route directly to [EngineType.VLC].
 *   3. Else start with [EngineType.EXO].
 */
fun resolveInitialEngineForVideo(
    preference: VideoEnginePreference,
    fileExtension: String?,
    rememberedEngine: EngineType? = null,
    isVlcAvailable: Boolean = true,
    streamUrl: String? = null
): EngineType {
    if (isVlcPreferredStreamUrl(streamUrl) && isVlcAvailable) {
        return EngineType.VLC
    }
    return when (preference) {
        VideoEnginePreference.EXO -> EngineType.EXO
        VideoEnginePreference.VLC -> if (isVlcAvailable) EngineType.VLC else EngineType.EXO
        VideoEnginePreference.AUTO -> {
            when {
                rememberedEngine == EngineType.VLC && isVlcAvailable -> EngineType.VLC
                rememberedEngine == EngineType.EXO -> EngineType.EXO
                fileExtension != null &&
                    fileExtension.lowercase(Locale.ROOT).removePrefix(".") in VLC_PREFERRED_EXTENSIONS &&
                    isVlcAvailable -> EngineType.VLC
                else -> EngineType.EXO
            }
        }
    }
}

/**
 * Decides whether playback should automatically switch to a fallback engine.
 * Guarantees no engine loops: only switches from [EngineType.EXO] -> [EngineType.VLC]
 * in [VideoEnginePreference.AUTO] mode when [EngineType.VLC] has not been tried yet for this video.
 */
fun decideFallbackEngine(
    preference: VideoEnginePreference,
    currentEngine: EngineType,
    attemptedEnginesForVideo: Set<EngineType>,
    reason: EngineFallbackReason,
    isVlcAvailable: Boolean = true
): EngineType? {
    if (preference != VideoEnginePreference.AUTO) return null
    if (currentEngine != EngineType.EXO) return null
    if (!isVlcAvailable) return null
    if (!reason.allowsFallback) return null
    if (EngineType.VLC in attemptedEnginesForVideo) return null
    return EngineType.VLC
}

/**
 * Classifies Media3/ExoPlayer PlaybackException error codes into an [EngineFallbackReason].
 * Uses numeric PlaybackException constants so this pure function stays unit-testable without Media3 mocks.
 */
fun classifyExoPlaybackError(
    errorCode: Int,
    causeClassName: String? = null,
    message: String? = null,
    isNetworkStream: Boolean = false
): EngineFallbackReason {
    // PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND = 2005
    if (errorCode == 2005 || causeClassName?.contains("FileNotFoundException", ignoreCase = true) == true) {
        return EngineFallbackReason.FILE_NOT_FOUND
    }

    // Parsing / container errors (3001..3004) & Decoder / AudioTrack errors (4001..4005, 5001..5002)
    val isUnsupportedCode = errorCode in 3001..3004 ||
        errorCode in 4001..4005 ||
        errorCode == 5001 ||
        errorCode == 5002

    if (isUnsupportedCode) {
        return EngineFallbackReason.UNSUPPORTED_CONTAINER_OR_CODEC
    }

    val combined = "${causeClassName.orEmpty()} ${message.orEmpty()}"
    val looksLikeFormatOrCodecError = combined.contains("UnrecognizedInputFormat", ignoreCase = true) ||
        combined.contains("DecoderInitialization", ignoreCase = true) ||
        combined.contains("MediaCodec", ignoreCase = true) ||
        combined.contains("Unsupported", ignoreCase = true) ||
        combined.contains("ParserException", ignoreCase = true)

    return when {
        looksLikeFormatOrCodecError -> EngineFallbackReason.UNSUPPORTED_CONTAINER_OR_CODEC
        isNetworkStream -> EngineFallbackReason.NETWORK_STREAM_ERROR
        else -> EngineFallbackReason.OTHER_ERROR
    }
}
