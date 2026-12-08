package com.rhythmcoders.riyasakhi.reminders

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.rhythmcoders.riyasakhi.MainActivity
import com.rhythmcoders.riyasakhi.R
import com.rhythmcoders.riyasakhi.data.model.Bike
import com.rhythmcoders.riyasakhi.data.model.DocType
import com.rhythmcoders.riyasakhi.domain.DocAlert
import com.rhythmcoders.riyasakhi.domain.ServiceAlert
import com.rhythmcoders.riyasakhi.domain.Status
import com.rhythmcoders.riyasakhi.ui.common.itemLabelRes

object Channels {
    const val ODOMETER = "odometer_prompts"
    const val SERVICE = "service_alerts"
    const val DOCUMENT = "document_alerts"
}

/** Builds and posts the three kinds of reminder notification. */
class ReminderNotifier(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val system = context.getSystemService(NotificationManager::class.java)
        fun channel(id: String, name: Int, description: Int, importance: Int) {
            val c = NotificationChannel(id, context.getString(name), importance)
            c.description = context.getString(description)
            system.createNotificationChannel(c)
        }
        channel(Channels.ODOMETER, R.string.channel_odometer_name, R.string.channel_odometer_desc, NotificationManager.IMPORTANCE_DEFAULT)
        channel(Channels.SERVICE, R.string.channel_service_name, R.string.channel_service_desc, NotificationManager.IMPORTANCE_HIGH)
        channel(Channels.DOCUMENT, R.string.channel_document_name, R.string.channel_document_desc, NotificationManager.IMPORTANCE_DEFAULT)
    }

    /** False when the rider (or Android 13+ permission) has turned notifications off. */
    fun canNotify(): Boolean = manager.areNotificationsEnabled()

    /** "How far is your bike now?" Opens the quick-entry screen for that bike. */
    fun odometerPrompt(bike: Bike) {
        post(
            id = ODOMETER_ID_BASE + bike.id.toInt(),
            builder = base(Channels.ODOMETER)
                .setContentTitle(context.getString(R.string.notif_odometer_title))
                .setContentText(context.getString(R.string.notif_odometer_text, bike.nickname))
                .setContentIntent(openApp(odometerBikeId = bike.id, requestCode = ODOMETER_ID_BASE + bike.id.toInt())),
        )
    }

    /** One summary for everything that newly became due soon or overdue. */
    fun serviceAlerts(alerts: List<ServiceAlert>) {
        val lines = alerts.map { a ->
            val item = itemLabelRes(a.itemKey)?.let(context::getString) ?: a.itemKey
            context.getString(R.string.notif_service_line, a.bikeNickname, item, context.getString(statusLabel(a.status)))
        }
        post(
            id = SERVICE_ID,
            builder = base(Channels.SERVICE)
                .setContentTitle(context.getString(R.string.notif_service_title))
                .setContentText(context.resources.getQuantityString(R.plurals.notif_service_summary, alerts.size, alerts.size))
                .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
                .setContentIntent(openApp(requestCode = SERVICE_ID)),
        )
    }

    fun documentAlerts(alerts: List<DocAlert>) {
        val lines = alerts.map { a ->
            val name = a.document.label?.takeIf { it.isNotBlank() } ?: context.getString(docTypeLabel(a.document.type))
            val owner = a.bikeNickname?.let { "$name ($it)" } ?: name
            when {
                a.daysLeft < 0 -> context.getString(R.string.notif_doc_expired, owner)
                a.daysLeft == 0 -> context.getString(R.string.notif_doc_expires_today, owner)
                else -> context.resources.getQuantityString(R.plurals.notif_doc_expires_in, a.daysLeft, owner, a.daysLeft)
            }
        }
        post(
            id = DOCUMENT_ID,
            builder = base(Channels.DOCUMENT)
                .setContentTitle(context.getString(R.string.notif_doc_title))
                .setContentText(lines.first())
                .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
                .setContentIntent(openApp(requestCode = DOCUMENT_ID)),
        )
    }

    private fun base(channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_notification)
        .setAutoCancel(true)

    @SuppressLint("MissingPermission") // canNotify() is checked by the caller, and again here
    private fun post(id: Int, builder: NotificationCompat.Builder) {
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (allowed) manager.notify(id, builder.build())
    }

    private fun openApp(odometerBikeId: Long? = null, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (odometerBikeId != null) putExtra(MainActivity.EXTRA_OPEN_ODOMETER_BIKE_ID, odometerBikeId)
        }
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun statusLabel(status: Status) = when (status) {
        Status.OK -> R.string.status_ok
        Status.DUE_SOON -> R.string.status_due_soon
        Status.OVERDUE -> R.string.status_overdue
    }

    private fun docTypeLabel(type: DocType) = when (type) {
        DocType.REVENUE_LICENCE -> R.string.doc_revenue_licence
        DocType.INSURANCE -> R.string.doc_insurance
        DocType.EMISSION_TEST -> R.string.doc_emission_test
        DocType.DRIVING_LICENCE -> R.string.doc_driving_licence
        DocType.OTHER -> R.string.doc_other
    }

    private companion object {
        const val SERVICE_ID = 2
        const val DOCUMENT_ID = 3
        const val ODOMETER_ID_BASE = 1000
    }
}
