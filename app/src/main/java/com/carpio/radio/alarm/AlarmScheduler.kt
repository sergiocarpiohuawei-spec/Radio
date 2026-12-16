package com.carpio.radio.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.carpio.radio.data.AlarmConfig
import com.carpio.radio.ui.MainActivity
import java.util.Calendar

object AlarmScheduler {

    private fun pending(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, 1, Intent(context, AlarmReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /** Próximo momento en que debe sonar, o null si está desactivado. */
    fun nextTrigger(config: AlarmConfig, now: Calendar = Calendar.getInstance()): Long? {
        if (!config.enabled) return null
        for (offset in 0..7) {
            val c = (now.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, offset)
                set(Calendar.HOUR_OF_DAY, config.hour)
                set(Calendar.MINUTE, config.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (c.timeInMillis <= now.timeInMillis) continue
            if (config.days.isEmpty() || c.get(Calendar.DAY_OF_WEEK) in config.days) return c.timeInMillis
        }
        return null
    }

    fun schedule(context: Context, config: AlarmConfig) {
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(pending(context))
        val at = nextTrigger(config) ?: return
        val show = PendingIntent.getActivity(
            context, 2, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pending(context))
    }
}
