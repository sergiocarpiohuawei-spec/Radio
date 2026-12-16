package com.carpio.radio.alarm

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.media3.common.C
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.carpio.radio.data.Repository
import com.carpio.radio.playback.PlaybackEvents
import com.carpio.radio.playback.PlaybackService
import com.carpio.radio.playback.toMediaItem
import com.google.common.util.concurrent.MoreExecutors

/** Hace sonar la emisora elegida a la hora del despertador. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val config = Repository.alarm.value
        // Programa la siguiente repetición antes de nada.
        if (config.days.isEmpty()) Repository.setAlarm(config.copy(enabled = false))
        AlarmScheduler.schedule(app, Repository.alarm.value)

        val favorites = Repository.favorites.value
        val station = config.stationId?.let { Repository.find(it) } ?: favorites.firstOrNull() ?: return
        val pending = goAsync()
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        future.addListener({
            try {
                val controller = future.get()
                PlaybackEvents.alarmRinging.value = true
                val idx = favorites.indexOfFirst { it.id == station.id }
                if (idx >= 0) {
                    controller.setMediaItems(favorites.map { it.toMediaItem(it.primaryUrl, false) }, idx, C.TIME_UNSET)
                } else {
                    controller.setMediaItem(station.toMediaItem(station.primaryUrl, false))
                }
                controller.volume = 1f
                controller.prepare()
                controller.play()
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }, MoreExecutors.directExecutor())
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmScheduler.schedule(context.applicationContext, Repository.alarm.value)
    }
}
