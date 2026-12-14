package com.pulse.player.player

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

enum class AudioOutputCategory {
    DEFAULT,
    SPEAKER,
    WIRED,
    BLUETOOTH
}

data class AudioOutputDevice(
    val id: Int?,
    val name: String,
    val category: AudioOutputCategory,
    val isSelected: Boolean
)

object AudioOutputHelper {
    const val ACTION_SET_AUDIO_OUTPUT = "com.pulse.player.ACTION_SET_AUDIO_OUTPUT"
    const val EXTRA_AUDIO_DEVICE_ID = "extra_audio_device_id"
    const val DEVICE_ID_DEFAULT = -1

    fun categorizeDeviceType(type: Int): AudioOutputCategory? = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> AudioOutputCategory.SPEAKER
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_DEVICE -> AudioOutputCategory.WIRED
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> AudioOutputCategory.BLUETOOTH
        else -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                type == AudioDeviceInfo.TYPE_HEARING_AID
            ) {
                AudioOutputCategory.BLUETOOTH
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                (type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
            ) {
                AudioOutputCategory.BLUETOOTH
            } else {
                null
            }
        }
    }

    fun defaultLabelForCategory(category: AudioOutputCategory, type: Int): String = when (category) {
        AudioOutputCategory.DEFAULT -> "System Default"
        AudioOutputCategory.SPEAKER -> "Phone Speaker"
        AudioOutputCategory.WIRED -> if (type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            type == AudioDeviceInfo.TYPE_USB_DEVICE
        ) {
            "USB Audio"
        } else {
            "Wired Headphones"
        }
        AudioOutputCategory.BLUETOOTH -> "Bluetooth Audio"
    }

    fun getAvailableOutputDevices(
        context: Context,
        activeDeviceId: Int?
    ): List<AudioOutputDevice> {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return listOf(
                AudioOutputDevice(
                    id = null,
                    name = "System Default",
                    category = AudioOutputCategory.DEFAULT,
                    isSelected = true
                )
            )

        val rawDevices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val seenIds = HashSet<Int>()
        val mapped = rawDevices.mapNotNull { info ->
            val category = categorizeDeviceType(info.type) ?: return@mapNotNull null
            if (!seenIds.add(info.id)) return@mapNotNull null

            val product = info.productName?.toString()?.trim().orEmpty()
            val displayName = when {
                category == AudioOutputCategory.SPEAKER -> "Phone Speaker"
                product.isNotEmpty() && !product.equals(Build.MODEL, ignoreCase = true) -> product
                else -> defaultLabelForCategory(category, info.type)
            }
            AudioOutputDevice(
                id = info.id,
                name = displayName,
                category = category,
                isSelected = activeDeviceId == info.id
            )
        }.sortedWith(
            compareBy<AudioOutputDevice> {
                when (it.category) {
                    AudioOutputCategory.BLUETOOTH -> 0
                    AudioOutputCategory.WIRED -> 1
                    AudioOutputCategory.SPEAKER -> 2
                    AudioOutputCategory.DEFAULT -> 3
                }
            }.thenBy { it.name.lowercase() }
        )

        val defaultSelected = activeDeviceId == null || mapped.none { it.isSelected }
        return listOf(
            AudioOutputDevice(
                id = null,
                name = "System Default",
                category = AudioOutputCategory.DEFAULT,
                isSelected = defaultSelected
            )
        ) + mapped
    }

    fun findOutputDeviceById(context: Context, deviceId: Int): AudioDeviceInfo? {
        if (deviceId == DEVICE_ID_DEFAULT) return null
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return null
        return audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .firstOrNull { it.id == deviceId }
    }
}
