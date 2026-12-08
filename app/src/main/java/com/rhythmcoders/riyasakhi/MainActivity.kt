package com.rhythmcoders.riyasakhi

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.appcompat.app.AppCompatActivity
import com.rhythmcoders.riyasakhi.ui.nav.AppNavHost
import com.rhythmcoders.riyasakhi.ui.theme.RiyasakhiTheme

// AppCompatActivity (not ComponentActivity) so per-app language switching works on all API levels.
class MainActivity : AppCompatActivity() {
    // Set when the odometer notification was tapped; the nav host opens quick entry for that bike.
    private val openOdometerBikeId = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) readIntent(intent)
        setContent {
            RiyasakhiTheme {
                AppNavHost(
                    openOdometerBikeId = openOdometerBikeId.value,
                    onOdometerOpened = { openOdometerBikeId.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntent(intent)
    }

    private fun readIntent(intent: Intent?) {
        val id = intent?.getLongExtra(EXTRA_OPEN_ODOMETER_BIKE_ID, -1L) ?: -1L
        if (id >= 0) openOdometerBikeId.value = id
    }

    companion object {
        const val EXTRA_OPEN_ODOMETER_BIKE_ID = "open_odometer_bike_id"
    }
}
