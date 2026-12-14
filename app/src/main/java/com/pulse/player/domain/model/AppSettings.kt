package com.pulse.player.domain.model

import androidx.compose.runtime.Immutable

enum class AppThemeMode(val displayName: String, val shortLabel: String) {
    SYSTEM("System default", "System"),
    LIGHT("Light", "Light"),
    DARK("Black", "Black"),
    DARK_GRAY("Dark gray", "Dark gray")
}

enum class BlurIntensity(
    val displayName: String,
    val blurScale: Float,
    val alphaMultiplier: Float
) {
    LOW("Low", 0.45f, 1.18f),
    MEDIUM("Medium", 1.0f, 1.0f),
    HIGH("High", 1.55f, 0.84f)
}

enum class ProfileAccentColor(
    val displayName: String,
    val colorValue: Long
) {
    ELECTRIC_TEAL("Electric Teal", 0xFF00E5FF),
    CYBER_VIOLET("Cyber Violet", 0xFF9D7BFF),
    EMERALD_MINT("Emerald Mint", 0xFF2EE59D),
    AMBER_GOLD("Amber Gold", 0xFFFFB74D),
    CORAL_ROSE("Coral Rose", 0xFFFF6B8B),
    COBALT_BLUE("Cobalt Blue", 0xFF4D94FF);

    companion object {
        fun fromIndex(index: Int): ProfileAccentColor {
            return entries.getOrElse(index.coerceIn(0, entries.lastIndex)) { ELECTRIC_TEAL }
        }
    }
}

enum class EqualizerPresetOption(
    val displayName: String,
    val bandLevelsMb: List<Int>
) {
    FLAT("Flat", listOf(0, 0, 0, 0, 0)),
    BASS_BOOST("Bass Boost", listOf(550, 350, 0, 100, 200)),
    PULSE_ARCADE("Pulse Chiptune", listOf(400, 150, -100, 300, 450)),
    ORCHESTRAL("Orchestral", listOf(300, 150, 50, 250, 400)),
    VOCAL_CLEAR("Vocal Clarity", listOf(-150, 100, 400, 350, 150)),
    ROCK_SYNTH("Synth / Rock", listOf(450, 200, -100, 250, 450)),
    CUSTOM("Custom", listOf(0, 0, 0, 0, 0))
}

@Immutable
data class EqualizerBandSpec(
    val index: Int,
    val centerFreqHz: Int,
    val label: String
)

val DEFAULT_EQUALIZER_BANDS = listOf(
    EqualizerBandSpec(0, 60, "60 Hz"),
    EqualizerBandSpec(1, 230, "230 Hz"),
    EqualizerBandSpec(2, 910, "910 Hz"),
    EqualizerBandSpec(3, 3600, "3.6 kHz"),
    EqualizerBandSpec(4, 14000, "14 kHz")
)

@Immutable
data class AppSettings(
    val displayName: String = DEFAULT_DISPLAY_NAME,
    val avatarAccentIndex: Int = 0,
    val gaplessPlayback: Boolean = true,
    val crossfadeSeconds: Int = 0,
    val autoplaySimilarTracks: Boolean = true,
    val audioFocusAndHeadset: Boolean = true,
    val playbackSpeed: Float = 1.0f,
    val minTrackDurationSeconds: Int = DEFAULT_MIN_DURATION_SECONDS,
    val excludedFolders: Set<String> = emptySet(),
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val dynamicSystemColors: Boolean = false,
    val blurIntensity: BlurIntensity = BlurIntensity.MEDIUM,
    val dynamicAlbumArtColors: Boolean = true,
    val keepScreenOnNowPlaying: Boolean = false,
    val privateSession: Boolean = false,
    val equalizerEnabled: Boolean = false,
    val equalizerPreset: EqualizerPresetOption = EqualizerPresetOption.FLAT,
    val equalizerBandsMb: List<Int> = EqualizerPresetOption.FLAT.bandLevelsMb,
    val bassBoostStrength: Int = 0
) {
    val profileAccent: ProfileAccentColor
        get() = ProfileAccentColor.fromIndex(avatarAccentIndex)

    val avatarInitials: String
        get() {
            val parts = displayName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            return when {
                parts.isEmpty() -> "V"
                parts.size == 1 -> parts[0].take(1).uppercase()
                else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
            }
        }

    companion object {
        const val DEFAULT_DISPLAY_NAME = "Pulse Listener"
        const val DEFAULT_MIN_DURATION_SECONDS = 10
        val SUPPORTED_PLAYBACK_SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val SUPPORTED_MIN_DURATIONS = listOf(10, 30, 60)
    }
}

@Immutable
data class DeviceFolder(
    val path: String,
    val displayName: String,
    val trackCount: Int,
    val isExcluded: Boolean
)

@Immutable
data class RecentPlayRecord(
    val historyId: Long,
    val songId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtUri: String?,
    val contentUri: String,
    val durationMs: Long,
    val playedAtMs: Long
)

@Immutable
data class MostPlayedSongStat(
    val songId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtUri: String?,
    val playCount: Int,
    val totalListenedMs: Long
)

@Immutable
data class TopArtistStat(
    val artist: String,
    val playCount: Int,
    val totalListenedMs: Long,
    val sampleArtUri: String?
)

@Immutable
data class ListeningStats(
    val totalTracksInLibrary: Int = 0,
    val totalListeningMs: Long = 0L,
    val totalPlays: Int = 0,
    val mostPlayedSongs: List<MostPlayedSongStat> = emptyList(),
    val topArtists: List<TopArtistStat> = emptyList()
)
