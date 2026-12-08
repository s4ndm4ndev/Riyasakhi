package com.rhythmcoders.riyasakhi.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rhythmcoders.riyasakhi.R
import com.rhythmcoders.riyasakhi.domain.OemBrand

@StringRes
private fun brandName(brand: OemBrand) = when (brand) {
    OemBrand.XIAOMI -> R.string.brand_xiaomi
    OemBrand.OPPO -> R.string.brand_oppo
    OemBrand.REALME -> R.string.brand_realme
    OemBrand.VIVO -> R.string.brand_vivo
    OemBrand.SAMSUNG -> R.string.brand_samsung
    OemBrand.HUAWEI -> R.string.brand_huawei
    OemBrand.OTHER -> R.string.brand_other
}

@ArrayRes
private fun brandSteps(brand: OemBrand) = when (brand) {
    OemBrand.XIAOMI -> R.array.oem_steps_xiaomi
    OemBrand.OPPO -> R.array.oem_steps_oppo
    OemBrand.REALME -> R.array.oem_steps_realme
    OemBrand.VIVO -> R.array.oem_steps_vivo
    OemBrand.SAMSUNG -> R.array.oem_steps_samsung
    OemBrand.HUAWEI -> R.array.oem_steps_huawei
    OemBrand.OTHER -> R.array.oem_steps_other
}

/** Step-by-step help for phones whose battery saver stops reminders, picked by Build.MANUFACTURER. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersHelpScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val brand = OemBrand.fromManufacturer(Build.MANUFACTURER)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.help_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.help_intro))
            Text(stringResource(R.string.help_phone, stringResource(brandName(brand))), style = MaterialTheme.typography.titleMedium)

            stringArrayResource(brandSteps(brand)).forEachIndexed { index, step ->
                Text(stringResource(R.string.help_step, index + 1, step))
            }

            Button(
                onClick = {
                    // The list of apps exempt from battery optimisation needs no special permission.
                    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    runCatching { context.startActivity(intent) }.onFailure {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.help_open_battery_settings)) }

            Text(stringResource(R.string.help_footer), style = MaterialTheme.typography.bodySmall)
        }
    }
}
