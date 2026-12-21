package com.carpio.radio.playback

import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow

/** Por dónde sale el sonido en el móvil: lo normal (auriculares si hay) o el altavoz a la fuerza. */
object AudioOutput {
    /** true si se ha elegido «Este teléfono» con los auriculares conectados. */
    val preferSpeaker = MutableStateFlow(false)

    /** Se ha elegido el móvil mientras sonaba en un Chromecast: al desconectarlo, sigue aquí. */
    @Volatile var continueOnPhone = false

    fun isHeadphones(d: AudioDeviceInfo): Boolean = when (d.type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_HEADSET -> true
        else -> Build.VERSION.SDK_INT >= 31 &&
            (d.type == AudioDeviceInfo.TYPE_BLE_HEADSET || d.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
    }

    /** El altavoz del móvil, para forzarlo; null = que Android elija (auriculares si los hay). */
    fun target(am: AudioManager): AudioDeviceInfo? =
        if (!preferSpeaker.value) null
        else am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
}
