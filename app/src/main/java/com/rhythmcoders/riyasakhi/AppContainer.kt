package com.rhythmcoders.riyasakhi

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.rhythmcoders.riyasakhi.data.backup.BackupRepository
import com.rhythmcoders.riyasakhi.data.billing.PlayBillingGateway
import com.rhythmcoders.riyasakhi.data.billing.ProManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import com.rhythmcoders.riyasakhi.data.catalog.CatalogRepository
import com.rhythmcoders.riyasakhi.data.pdf.HistoryPdfRepository
import com.rhythmcoders.riyasakhi.data.db.AppDatabase
import com.rhythmcoders.riyasakhi.data.photos.DocumentPhotoStore
import com.rhythmcoders.riyasakhi.data.repo.BikeRepository
import com.rhythmcoders.riyasakhi.data.repo.DocumentRepository
import com.rhythmcoders.riyasakhi.data.repo.OdometerRepository
import com.rhythmcoders.riyasakhi.data.repo.ServiceRepository
import com.rhythmcoders.riyasakhi.data.repo.SettingsRepository
import com.rhythmcoders.riyasakhi.reminders.ReminderChecker
import com.rhythmcoders.riyasakhi.reminders.ReminderNotifier
import com.rhythmcoders.riyasakhi.reminders.ReminderScheduler

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * Manual dependency container (no Hilt, to keep startup lean).
 * Everything is `lazy` so nothing is built until first use.
 * Later phases add: scheduler, billing.
 */
class AppContainer(private val appContext: Context) {
    val database: AppDatabase by lazy { AppDatabase.create(appContext) }
    val catalog: CatalogRepository by lazy { CatalogRepository(appContext) }
    val settings: SettingsRepository by lazy { SettingsRepository(appContext.settingsDataStore) }
    val bikes: BikeRepository by lazy { BikeRepository(database, catalog) }
    val service: ServiceRepository by lazy { ServiceRepository(database) }
    val reminderNotifier: ReminderNotifier by lazy { ReminderNotifier(appContext) }
    val reminderChecker: ReminderChecker by lazy { ReminderChecker(bikes, database, settings, reminderNotifier) }
    val reminderScheduler: ReminderScheduler by lazy { ReminderScheduler(appContext, settings) }
    val pro: ProManager by lazy { ProManager(settings, PlayBillingGateway(appContext), CoroutineScope(SupervisorJob() + Dispatchers.Default)) }
    val documents: DocumentRepository by lazy { DocumentRepository(database, DocumentPhotoStore(appContext)) }
    val backup: BackupRepository by lazy { BackupRepository(appContext, database, settings, documents.photos, reminderScheduler) }
    val historyPdf: HistoryPdfRepository by lazy { HistoryPdfRepository(appContext, database, catalog) }
    val odometer: OdometerRepository by lazy { OdometerRepository(database) }
}
