package com.carpio.radio.playback

import android.Manifest
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.core.content.IntentCompat
import androidx.media3.common.C
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.carpio.radio.data.Repository
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * «Empezar a sonar con Bluetooth»: al conectar unos auriculares o el coche, suena la última
 * emisora. Solo con aparatos de audio (no relojes ni pulseras) y si no estaba ya sonando.
 */
class BluetoothReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BluetoothDevice.ACTION_ACL_CONNECTED) return
        if (!Repository.sound.value.bluetoothAutoPlay || !hasPermission(context)) return
        val device = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        val major = runCatching { device?.bluetoothClass?.majorDeviceClass }.getOrNull()
        if (major != null && major != BluetoothClass.Device.Major.AUDIO_VIDEO) return

        val app = context.applicationContext
        val pending = goAsync()
        MainScope().launch {
            try {
                // El audio Bluetooth tarda unos segundos en estar listo tras conectar.
                if (waitForBluetoothAudio(app)) play(app)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun waitForBluetoothAudio(context: Context): Boolean {
        val audio = context.getSystemService(AudioManager::class.java)
        repeat(16) {
            val ready = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
            }
            if (ready) return true
            delay(500)
        }
        return false
    }

    private fun play(app: Context) {
        val station = Repository.recents.value.firstOrNull() ?: Repository.favorites.value.firstOrNull() ?: return
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        future.addListener({
            val c = runCatching { future.get() }.getOrNull() ?: return@addListener
            if (!c.isPlaying && !PlaybackEvents.casting.value) {
                val favorites = Repository.favorites.value
                val idx = favorites.indexOfFirst { it.id == station.id }
                if (idx >= 0) c.setMediaItems(favorites.map { it.toMediaItem(it.primaryUrl, false) }, idx, C.TIME_UNSET)
                else c.setMediaItem(station.toMediaItem(station.primaryUrl, false))
                c.prepare()
                c.play()
            }
            // Se suelta el mando al poco: el servicio sigue sonando por su cuenta.
            MainScope().launch { delay(3_000); c.release() }
        }, MoreExecutors.directExecutor())
    }

    companion object {
        /** Desde Android 12 hace falta el permiso «Dispositivos cercanos». */
        fun hasPermission(context: Context): Boolean =
            Build.VERSION.SDK_INT < 31 ||
                context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    }
}
