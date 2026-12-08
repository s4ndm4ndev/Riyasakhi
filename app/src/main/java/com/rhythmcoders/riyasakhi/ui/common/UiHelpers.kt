package com.rhythmcoders.riyasakhi.ui.common

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rhythmcoders.riyasakhi.AppContainer
import com.rhythmcoders.riyasakhi.R
import com.rhythmcoders.riyasakhi.RiyasakhiApp
import com.rhythmcoders.riyasakhi.domain.Dimension
import com.rhythmcoders.riyasakhi.domain.EffectiveInterval
import com.rhythmcoders.riyasakhi.domain.ItemState
import com.rhythmcoders.riyasakhi.domain.SOURCE_GENERIC_OIL
import com.rhythmcoders.riyasakhi.domain.SOURCE_LOCAL_PRACTICE
import com.rhythmcoders.riyasakhi.domain.SOURCE_USER_SETTING
import com.rhythmcoders.riyasakhi.domain.Status
import com.rhythmcoders.riyasakhi.ui.theme.RiyasakhiColors
import java.text.NumberFormat

/** The app container, for building ViewModels. */
@Composable
fun rememberContainer(): AppContainer =
    (LocalContext.current.applicationContext as RiyasakhiApp).container

fun formatKm(km: Int): String = NumberFormat.getIntegerInstance().format(km)

/** Label for a catalog item, or null if we have no string for it yet. */
@StringRes
fun itemLabelRes(itemKey: String): Int? = when (itemKey) {
    "engine_oil" -> R.string.item_engine_oil
    "air_filter" -> R.string.item_air_filter
    "spark_plug" -> R.string.item_spark_plug
    "gear_oil" -> R.string.item_gear_oil
    "brakes" -> R.string.item_brakes
    "tyres" -> R.string.item_tyres
    "chain" -> R.string.item_chain
    "drive_belt" -> R.string.item_drive_belt
    "battery" -> R.string.item_battery
    else -> null
}

@Composable
fun itemLabel(itemKey: String): String =
    itemLabelRes(itemKey)?.let { stringResource(it) } ?: itemKey

/** The words for a source token, or null if [raw] is a real citation that is shown as written. */
@StringRes
fun sourceRes(raw: String): Int? = when (raw) {
    SOURCE_USER_SETTING -> R.string.source_user_setting
    SOURCE_GENERIC_OIL -> R.string.source_generic_oil
    SOURCE_LOCAL_PRACTICE -> R.string.source_local_practice
    else -> null
}

@Composable
fun sourceText(raw: String): String = sourceRes(raw)?.let { stringResource(it) } ?: raw

/** All sources of an interval in the rider's language ("Your setting; Honda owner's manual, p. 42"). */
@Composable
fun sourceLine(interval: EffectiveInterval): String =
    listOfNotNull(interval.kmSource, interval.monthsSource).distinct().map { sourceText(it) }.joinToString("; ")

/** "340 km left", "12 days left", "120 km overdue"... whichever is nearer. */
@Composable
fun remainingText(state: ItemState): String {
    val s = state.status
    return when (s.nearest) {
        Dimension.KM -> {
            val km = s.kmRemaining ?: 0
            if (km >= 0) stringResource(R.string.remaining_km_left, formatKm(km))
            else stringResource(R.string.remaining_km_over, formatKm(-km))
        }
        Dimension.TIME -> {
            val days = s.daysRemaining ?: 0
            if (days >= 0) pluralStringResource(R.plurals.remaining_days_left, days, days)
            else pluralStringResource(R.plurals.remaining_days_over, -days, -days)
        }
        null -> ""
    }
}

@Composable
fun statusColor(status: Status): Color = when (status) {
    Status.OK -> RiyasakhiColors.status.ok
    Status.DUE_SOON -> RiyasakhiColors.status.dueSoon
    Status.OVERDUE -> RiyasakhiColors.status.overdue
}

private fun statusIcon(status: Status): ImageVector = when (status) {
    Status.OK -> Icons.Filled.CheckCircle
    Status.DUE_SOON -> Icons.Filled.Warning
    Status.OVERDUE -> Icons.Filled.Close
}

@StringRes
private fun statusLabelRes(status: Status): Int = when (status) {
    Status.OK -> R.string.status_ok
    Status.DUE_SOON -> R.string.status_due_soon
    Status.OVERDUE -> R.string.status_overdue
}

/** Colour + icon + word, never colour alone. [label] defaults to OK / Due soon / Overdue. */
@Composable
fun StatusBadge(status: Status, modifier: Modifier = Modifier, label: String = stringResource(statusLabelRes(status))) {
    val color = statusColor(status)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(statusIcon(status), contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = color, fontWeight = FontWeight.Bold)
    }
}
