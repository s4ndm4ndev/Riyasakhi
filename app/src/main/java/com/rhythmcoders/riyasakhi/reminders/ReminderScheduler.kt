package com.rhythmcoders.riyasakhi.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.rhythmcoders.riyasakhi.data.repo.SettingsRepository
import com.rhythmcoders.riyasakhi.domain.ReminderDefaults
import com.rhythmcoders.riyasakhi.domain.ReminderTiming
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/**
 * Arms ONE inexact alarm (a 30 minute window, no exact-alarm permission) at the rider's chosen time,
 * plus a 24h WorkManager job that re-arms it and runs the same check if the alarm was missed.
 */
class ReminderScheduler(
    private val context: Context,
    private val settings: SettingsRepository,
) {
    suspend fun scheduleNext(now: ZonedDateTime = ZonedDateTime.now()) {
        val minutes = settings.reminderMinutes.first()
        val trigger = ReminderTiming.nextTrigger(now, minutes, settings.lastReminderRun.first())
        val alarms = context.getSystemService(AlarmManager::class.java)
        alarms.setWindow(
            AlarmManager.RTC_WAKEUP,
            trigger.toInstant().toEpochMilli(),
            ReminderDefaults.ALARM_WINDOW_MS,
            alarmIntent(),
        )
        enqueueFallback()
    }

    private fun alarmIntent(): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
        return PendingIntent.getBroadcast(context, REQUEST_CODE, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun enqueueFallback() {
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(24, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    private companion object {
        const val REQUEST_CODE = 7001
        const val WORK_NAME = "reminder_fallback"
    }
}
