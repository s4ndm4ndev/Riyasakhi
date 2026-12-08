package com.rhythmcoders.riyasakhi.reminders

import com.rhythmcoders.riyasakhi.data.db.AppDatabase
import com.rhythmcoders.riyasakhi.data.repo.BikeRepository
import com.rhythmcoders.riyasakhi.data.repo.SettingsRepository
import com.rhythmcoders.riyasakhi.domain.ReminderPlan
import com.rhythmcoders.riyasakhi.domain.ReminderPlanner
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/**
 * The daily check, used by the alarm and the WorkManager safety net.
 * It recomputes every status from scratch, then notifies only about what is new.
 * Calling it twice in a row is harmless.
 */
class ReminderChecker(
    private val bikes: BikeRepository,
    private val db: AppDatabase,
    private val settings: SettingsRepository,
    private val notifier: ReminderNotifier,
) {
    suspend fun run(today: LocalDate = LocalDate.now()): ReminderPlan? {
        val plan = ReminderPlanner.plan(
            today = today,
            frequency = settings.reminderFrequency.first(),
            state = settings.reminderState(),
            bikes = bikes.observeStatuses(today).first(),
            documents = db.vehicleDocumentDao().getAll(),
        )
        // Notifications off: say nothing and remember nothing, so they appear if the rider turns them on.
        if (!notifier.canNotify()) return null

        notifier.ensureChannels()
        plan.odometerBikes.forEach(notifier::odometerPrompt)
        if (plan.serviceAlerts.isNotEmpty()) notifier.serviceAlerts(plan.serviceAlerts)
        if (plan.docAlerts.isNotEmpty()) notifier.documentAlerts(plan.docAlerts)
        settings.saveReminderState(plan.newState)
        return plan
    }
}
