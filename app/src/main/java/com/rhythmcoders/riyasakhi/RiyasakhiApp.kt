package com.rhythmcoders.riyasakhi

import android.app.Application
import android.os.StrictMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class RiyasakhiApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) enableStrictMode()
        container = AppContainer(this)
        // Every app open: make sure channels exist and tomorrow's reminder alarm is armed (off the main thread).
        CoroutineScope(Dispatchers.Default).launch {
            container.reminderNotifier.ensureChannels()
            container.reminderScheduler.scheduleNext()
            container.documents.deleteOrphanPhotos()
            // Re-check Pro with Google Play. If Play cannot be reached, the cached answer stands.
            container.pro.refresh()
        }
    }

    private fun enableStrictMode() {
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().build(),
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder().detectAll().penaltyLog().build(),
        )
    }
}
