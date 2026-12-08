package com.rhythmcoders.riyasakhi.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.rhythmcoders.riyasakhi.RiyasakhiApp
import com.rhythmcoders.riyasakhi.domain.ReminderTiming
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private fun Context.container() = (applicationContext as RiyasakhiApp).container

/** The daily alarm fired: run the check, then arm tomorrow's alarm. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val container = context.container()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                // Recorded first, so anything re-arming the alarm now moves on to tomorrow.
                container.settings.setLastReminderRun(LocalDate.now())
                container.reminderChecker.run()
            } finally {
                container.reminderScheduler.scheduleNext()
                pending.finish()
            }
        }
    }
}

/** Alarms are lost on reboot, time changes and app updates, so re-arm them. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val container = context.container()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                container.reminderScheduler.scheduleNext()
            } finally {
                pending.finish()
            }
        }
    }
}

/** Safety net: if the alarm was blocked by a battery saver, this still re-arms it and runs the check. */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = applicationContext.container()
        val now = LocalTime.now()
        val reminderMinutes = container.settings.reminderMinutes.first()
        if (ReminderTiming.fallbackShouldRun(now.hour * 60 + now.minute, reminderMinutes)) {
            container.settings.setLastReminderRun(LocalDate.now())
            container.reminderChecker.run()
        }
        container.reminderScheduler.scheduleNext()
        return Result.success()
    }
}
