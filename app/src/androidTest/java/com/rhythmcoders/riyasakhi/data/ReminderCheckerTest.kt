package com.rhythmcoders.riyasakhi.data

import android.app.NotificationManager
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.rhythmcoders.riyasakhi.data.catalog.CatalogRepository
import com.rhythmcoders.riyasakhi.data.db.AppDatabase
import com.rhythmcoders.riyasakhi.data.model.OilType
import com.rhythmcoders.riyasakhi.data.model.VehicleType
import com.rhythmcoders.riyasakhi.data.repo.BikeRepository
import com.rhythmcoders.riyasakhi.data.repo.NewBike
import com.rhythmcoders.riyasakhi.data.repo.SettingsRepository
import com.rhythmcoders.riyasakhi.reminders.Channels
import com.rhythmcoders.riyasakhi.reminders.ReminderChecker
import com.rhythmcoders.riyasakhi.reminders.ReminderNotifier
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Runs the real checker against an in-memory database and looks at the notifications Android shows. */
@RunWith(AndroidJUnit4::class)
class ReminderCheckerTest {
    @get:Rule
    val permission: GrantPermissionRule = GrantPermissionRule.grant(android.Manifest.permission.POST_NOTIFICATIONS)

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var bikes: BikeRepository
    private lateinit var settings: SettingsRepository
    private lateinit var checker: ReminderChecker
    private lateinit var manager: NotificationManager
    private val today = LocalDate.of(2026, 6, 1)

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        bikes = BikeRepository(db, CatalogRepository(context))
        val file = File(context.cacheDir, "reminder-test-${System.nanoTime()}.preferences_pb")
        settings = SettingsRepository(PreferenceDataStoreFactory.create { file })
        checker = ReminderChecker(bikes, db, settings, ReminderNotifier(context))
        manager = context.getSystemService(NotificationManager::class.java)
        manager.cancelAll()
    }

    @After fun tearDown() {
        manager.cancelAll()
        db.close()
    }

    private fun active(channel: String) = manager.activeNotifications.filter { it.notification.channelId == channel }

    /** Android posts and cancels notifications asynchronously, so give it a moment on a busy emulator. */
    private suspend fun waitFor(condition: () -> Boolean) {
        var tries = 0
        while (!condition() && tries++ < 100) kotlinx.coroutines.delay(50)
    }

    @Test fun overdueOilAndStaleOdometerPostNotificationsOnlyOnce() = runBlocking {
        // 2,000 km generic oil limit, 2,500 km since the last oil change: overdue. Reading is from today, so no odometer prompt yet.
        bikes.create(NewBike("Dio", VehicleType.SCOOTER, null, OilType.UNKNOWN, currentKm = 12_500, lastOilKm = 10_000, lastOilDate = null), today)

        val first = checker.run(today)!!
        assertEquals(1, first.serviceAlerts.size)
        waitFor { active(Channels.SERVICE).isNotEmpty() }
        assertEquals(1, active(Channels.SERVICE).size)

        manager.cancelAll()
        waitFor { active(Channels.SERVICE).isEmpty() }
        checker.run(today.plusDays(1))
        kotlinx.coroutines.delay(1_000) // long enough for a wrongly repeated one to show up
        assertTrue("same overdue item must not be announced again", active(Channels.SERVICE).isEmpty())
    }

    @Test fun odometerPromptAppearsWhenReadingIsOldAndOpensTheApp() = runBlocking {
        bikes.create(NewBike("Dio", VehicleType.SCOOTER, null, OilType.UNKNOWN, currentKm = 12_000, lastOilKm = null, lastOilDate = null), today)
        checker.run(today.plusDays(8))
        waitFor { active(Channels.ODOMETER).isNotEmpty() }
        val prompt = active(Channels.ODOMETER).single()
        assertTrue(prompt.notification.contentIntent != null)
    }
}
