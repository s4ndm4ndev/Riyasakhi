package com.rhythmcoders.riyasakhi.ui.nav

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.core.os.LocaleListCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.rhythmcoders.riyasakhi.BuildConfig
import com.rhythmcoders.riyasakhi.ui.about.AboutScreen
import com.rhythmcoders.riyasakhi.ui.addbike.AddBikeScreen
import com.rhythmcoders.riyasakhi.ui.editbike.EditBikeScreen
import com.rhythmcoders.riyasakhi.ui.backup.BackupScreen
import com.rhythmcoders.riyasakhi.ui.common.rememberContainer
import com.rhythmcoders.riyasakhi.ui.debug.DebugScreen
import com.rhythmcoders.riyasakhi.ui.detail.BikeDetailScreen
import com.rhythmcoders.riyasakhi.ui.documents.DocumentEditorScreen
import com.rhythmcoders.riyasakhi.ui.documents.DocumentsScreen
import com.rhythmcoders.riyasakhi.ui.history.HistoryScreen
import com.rhythmcoders.riyasakhi.ui.home.HomeScreen
import com.rhythmcoders.riyasakhi.ui.language.LanguageScreen
import com.rhythmcoders.riyasakhi.ui.notifications.NotificationPrimerScreen
import com.rhythmcoders.riyasakhi.ui.odometer.OdometerScreen
import com.rhythmcoders.riyasakhi.ui.pro.ProScreen
import com.rhythmcoders.riyasakhi.ui.settings.RemindersHelpScreen
import com.rhythmcoders.riyasakhi.ui.settings.SettingsScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object Routes {
    const val LANGUAGE = "language"
    const val HOME = "home"
    const val ADD_BIKE = "add_bike"
    const val ODOMETER = "odometer/{bikeId}"
    const val DETAIL = "bike/{bikeId}"
    const val HISTORY = "history/{bikeId}"
    const val DOCUMENTS = "documents"
    const val DOCUMENT_EDIT = "document/{docId}"
    const val BACKUP = "backup"
    const val PRO = "pro"
    const val ABOUT = "about"
    const val EDIT_BIKE = "edit_bike/{bikeId}"
    const val SETTINGS = "settings"
    const val REMINDERS_HELP = "reminders_help"
    const val PRIMER = "notification_primer"
    const val DEBUG = "debug"

    fun editBike(bikeId: Long) = "edit_bike/$bikeId"
    fun odometer(bikeId: Long) = "odometer/$bikeId"
    fun documentEdit(docId: Long?) = "document/${docId ?: -1}"
    fun detail(bikeId: Long) = "bike/$bikeId"
    fun history(bikeId: Long) = "history/$bikeId"
}

@Composable
fun AppNavHost(openOdometerBikeId: Long? = null, onOdometerOpened: () -> Unit = {}) {
    val container = rememberContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Decide the start screen once, before the first real frame: language picker only on first launch.
    var start by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        start = if (container.settings.languageChosen.first()) Routes.HOME else Routes.LANGUAGE
    }
    val startDestination = start ?: return

    val navController = rememberNavController()
    // With a single bike, the first Home visit goes straight into that bike (back still reaches Home).
    var autoOpenDone by rememberSaveable { mutableStateOf(false) }
    val current by navController.currentBackStackEntryAsState()
    val route = current?.destination?.route
    // One bar for all main screens, so it stays still while they change.
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (route == Routes.HOME || route == Routes.DETAIL || route == Routes.DOCUMENTS) {
                MainBottomBar(
                    documentsSelected = route == Routes.DOCUMENTS,
                    currentBikeId = if (route == Routes.DETAIL) current?.arguments?.getLong("bikeId") else null,
                    onBikes = { navController.popBackStack(Routes.HOME, inclusive = false) },
                    onDocuments = {
                        navController.navigate(Routes.DOCUMENTS) {
                            popUpTo(Routes.HOME)
                            launchSingleTop = true
                        }
                    },
                    onAddBike = { navController.navigate(Routes.ADD_BIKE) },
                    onAddOdometer = { navController.navigate(Routes.odometer(it)) },
                )
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable(Routes.LANGUAGE) {
                LanguageScreen(defaultTag = BuildConfig.DEFAULT_LANGUAGE) { tag ->
                    scope.launch {
                        container.settings.setLanguageChosen()
                        navController.navigate(Routes.HOME) { popUpTo(Routes.LANGUAGE) { inclusive = true } }
                        // Recreates the activity with the new language.
                        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
                    }
                }
            }
            composable(Routes.HOME) {
                HomeScreen(
                    onAddBike = { navController.navigate(Routes.ADD_BIKE) },
                    onOpenBike = { navController.navigate(Routes.detail(it)) },
                    autoOpenSingle = !autoOpenDone,
                    onAutoOpened = { autoOpenDone = true },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onOpenPro = { navController.navigate(Routes.PRO) },
                    onOpenDebug = { navController.navigate(Routes.DEBUG) },
                )
            }
            composable(Routes.ADD_BIKE) {
                AddBikeScreen(
                    onClose = { navController.popBackStack() },
                    onLimitReached = { navController.navigate(Routes.PRO) { popUpTo(Routes.ADD_BIKE) { inclusive = true } } },
                    onSaved = {
                        scope.launch {
                            container.reminderScheduler.scheduleNext()
                            // After the first bike: explain reminders, then ask for the notification permission.
                            if (shouldShowPrimer(context, container.settings.notificationPrimerShown.first())) {
                                navController.navigate(Routes.PRIMER) { popUpTo(Routes.ADD_BIKE) { inclusive = true } }
                            } else {
                                navController.popBackStack()
                            }
                        }
                    },
                )
            }
            composable(Routes.PRIMER) {
                NotificationPrimerScreen(
                    onFinished = {
                        scope.launch {
                            container.settings.setNotificationPrimerShown()
                            navController.navigate(Routes.HOME) { popUpTo(Routes.PRIMER) { inclusive = true } }
                        }
                    },
                )
            }
            composable(Routes.DOCUMENTS) {
                DocumentsScreen(
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onAdd = { navController.navigate(Routes.documentEdit(null)) },
                    onOpen = { navController.navigate(Routes.documentEdit(it)) },
                )
            }
            composable(
                Routes.DOCUMENT_EDIT,
                arguments = listOf(navArgument("docId") { type = NavType.LongType }),
            ) { entry ->
                val id = entry.arguments?.getLong("docId") ?: -1L
                DocumentEditorScreen(
                    docId = id.takeIf { it >= 0 },
                    onClose = { navController.popBackStack() },
                    onOpenPro = { navController.navigate(Routes.PRO) },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                    onRemindersHelp = { navController.navigate(Routes.REMINDERS_HELP) },
                    onBackup = { navController.navigate(Routes.BACKUP) },
                    onPro = { navController.navigate(Routes.PRO) },
                    onEditBike = { navController.navigate(Routes.editBike(it)) },
                    onAbout = { navController.navigate(Routes.ABOUT) },
                )
            }
            composable(
                Routes.EDIT_BIKE,
                arguments = listOf(navArgument("bikeId") { type = NavType.LongType }),
            ) { entry ->
                EditBikeScreen(
                    bikeId = entry.arguments?.getLong("bikeId") ?: return@composable,
                    onBack = { navController.popBackStack() },
                    // The bike's screens are gone with it, so start again from Home.
                    onDeleted = { navController.navigate(Routes.HOME) { popUpTo(Routes.HOME) { inclusive = true } } },
                )
            }
            composable(Routes.ABOUT) { AboutScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.PRO) { ProScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.BACKUP) { BackupScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.REMINDERS_HELP) { RemindersHelpScreen(onBack = { navController.popBackStack() }) }
            composable(
                Routes.ODOMETER,
                arguments = listOf(navArgument("bikeId") { type = NavType.LongType }),
            ) { entry ->
                OdometerScreen(
                    bikeId = entry.arguments?.getLong("bikeId") ?: return@composable,
                    onClose = { navController.popBackStack() },
                )
            }
            composable(
                Routes.DETAIL,
                arguments = listOf(navArgument("bikeId") { type = NavType.LongType }),
            ) { entry ->
                val id = entry.arguments?.getLong("bikeId") ?: return@composable
                BikeDetailScreen(
                    bikeId = id,
                    onBack = { navController.popBackStack() },
                    onOpenHistory = { navController.navigate(Routes.history(id)) },
                    onEdit = { navController.navigate(Routes.editBike(id)) },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onOpenPro = { navController.navigate(Routes.PRO) },
                )
            }
            composable(
                Routes.HISTORY,
                arguments = listOf(navArgument("bikeId") { type = NavType.LongType }),
            ) { entry ->
                HistoryScreen(
                    bikeId = entry.arguments?.getLong("bikeId") ?: return@composable,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.DEBUG) { DebugScreen() }
        }
    }

    // Tapped the odometer reminder: go straight to quick entry (the graph exists by the time this runs).
    LaunchedEffect(openOdometerBikeId) {
        if (openOdometerBikeId != null) {
            navController.navigate(Routes.odometer(openOdometerBikeId))
            onOdometerOpened()
        }
    }
}

/** Android 13+ only, and only once, and only if the permission is not already granted. */
private fun shouldShowPrimer(context: Context, alreadyShown: Boolean): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !alreadyShown &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
