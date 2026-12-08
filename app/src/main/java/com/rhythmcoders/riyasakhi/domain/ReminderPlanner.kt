package com.rhythmcoders.riyasakhi.domain

import com.rhythmcoders.riyasakhi.data.model.Bike
import com.rhythmcoders.riyasakhi.data.model.VehicleDocument
import com.rhythmcoders.riyasakhi.data.repo.BikeStatus
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** How often to ask for an odometer reading. */
enum class ReminderFrequency(val days: Int) {
    WEEKLY(7),
    EVERY_3_DAYS(3),
    DAILY(1),
}

object ReminderDefaults {
    val FREQUENCY = ReminderFrequency.WEEKLY
    const val MINUTES_OF_DAY = 20 * 60 // 8:00 PM

    /** Days before expiry (and on the day) when a document reminder is sent. */
    val DOC_THRESHOLDS = listOf(30, 7, 1, 0)

    /** The alarm may fire any time inside this window after the chosen time (inexact alarm). */
    const val ALARM_WINDOW_MS = 30L * 60 * 1000
}

/** What we already told the rider, so the same thing is never announced twice. */
data class ReminderState(
    val lastOdometerPrompt: LocalDate? = null,
    /** "svc:<bikeId>:<item>" -> status name; "doc:<id>:<expiry>" -> threshold reached. */
    val notified: Map<String, String> = emptyMap(),
)

data class ServiceAlert(val bikeId: Long, val bikeNickname: String, val itemKey: String, val status: Status)

data class DocAlert(val document: VehicleDocument, val bikeNickname: String?, val daysLeft: Int)

data class ReminderPlan(
    val odometerBikes: List<Bike>,
    val serviceAlerts: List<ServiceAlert>,
    val docAlerts: List<DocAlert>,
    /** State to save once the notifications have actually been shown. */
    val newState: ReminderState,
) {
    val isEmpty: Boolean get() = odometerBikes.isEmpty() && serviceAlerts.isEmpty() && docAlerts.isEmpty()
}

object ReminderPlanner {

    /** Pure function: decides what to notify, given what we know and what we already announced. */
    fun plan(
        today: LocalDate,
        frequency: ReminderFrequency,
        state: ReminderState,
        bikes: List<BikeStatus>,
        documents: List<VehicleDocument>,
    ): ReminderPlan {
        val odometerBikes = bikes.map { it.bike }.filter { bike ->
            val latest = bikes.first { it.bike.id == bike.id }.latestReading
            val readingOld = latest == null || ChronoUnit.DAYS.between(latest.date, today) >= frequency.days
            val promptOld = state.lastOdometerPrompt == null ||
                ChronoUnit.DAYS.between(state.lastOdometerPrompt, today) >= frequency.days
            readingOld && promptOld
        }

        val notified = mutableMapOf<String, String>()
        val serviceAlerts = mutableListOf<ServiceAlert>()
        for (b in bikes) {
            for (item in b.items) {
                val status = item.status.status
                if (status == Status.OK) continue // forgotten, so it can be announced again later
                val key = "svc:${b.bike.id}:${item.interval.itemKey}"
                val previous = state.notified[key]?.let { runCatching { Status.valueOf(it) }.getOrNull() }
                if (previous == null || status.ordinal > previous.ordinal) {
                    serviceAlerts += ServiceAlert(b.bike.id, b.bike.nickname, item.interval.itemKey, status)
                }
                notified[key] = status.name
            }
        }

        val nicknames = bikes.associate { it.bike.id to it.bike.nickname }
        val docAlerts = mutableListOf<DocAlert>()
        for (doc in documents) {
            if (doc.bikeId != null && doc.bikeId !in nicknames) continue // archived bike
            val daysLeft = ChronoUnit.DAYS.between(today, doc.expiryDate).toInt()
            val reached = DocumentReminders.thresholdReached(daysLeft) ?: continue
            val key = "doc:${doc.id}:${doc.expiryDate}"
            val previous = state.notified[key]?.toIntOrNull()
            if (previous == null || reached < previous) {
                docAlerts += DocAlert(doc, doc.bikeId?.let(nicknames::get), daysLeft)
                notified[key] = reached.toString()
            } else {
                notified[key] = previous.toString()
            }
        }

        val prompted = if (odometerBikes.isNotEmpty()) today else state.lastOdometerPrompt
        return ReminderPlan(odometerBikes, serviceAlerts, docAlerts, ReminderState(prompted, notified))
    }
}

object DocumentReminders {
    /** The smallest threshold (30, 7, 1, 0) that [daysLeft] has reached, or null if more than 30 days remain. */
    fun thresholdReached(daysLeft: Int): Int? =
        ReminderDefaults.DOC_THRESHOLDS.filter { daysLeft <= it }.minOrNull()
}

object ReminderTiming {
    /**
     * When the daily alarm should be set: today at [minutesOfDay] if that is still ahead, OR if we are
     * inside today's delivery window and today's check has not run yet (otherwise simply opening the app
     * at 8:10 PM would push a pending 8:00 PM reminder to tomorrow). A time in the past fires at once.
     * Otherwise tomorrow.
     */
    fun nextTrigger(now: ZonedDateTime, minutesOfDay: Int, lastRun: LocalDate?): ZonedDateTime {
        val today = now.toLocalDate().atStartOfDay(now.zone).plusMinutes(minutesOfDay.toLong())
        val windowEnd = today.plusSeconds(ReminderDefaults.ALARM_WINDOW_MS / 1000)
        val stillDue = now.isBefore(windowEnd) && lastRun != now.toLocalDate()
        return if (now.isBefore(today) || stillDue) today else today.plusDays(1)
    }

    /** The 24h safety-net worker only acts once the chosen reminder time has passed today. */
    fun fallbackShouldRun(nowMinutesOfDay: Int, reminderMinutesOfDay: Int): Boolean =
        nowMinutesOfDay >= reminderMinutesOfDay
}
