package com.rhythmcoders.riyasakhi.ui.pro

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rhythmcoders.riyasakhi.R
import com.rhythmcoders.riyasakhi.data.billing.ProMessage
import com.rhythmcoders.riyasakhi.ui.common.rememberContainer
import com.rhythmcoders.riyasakhi.ui.theme.RiyasakhiColors
import kotlinx.coroutines.launch

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/**
 * What Pro adds, the price from Google Play, buy and restore. Only ever opened when the rider taps
 * a Pro feature or the Pro row in Settings, never on launch.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProScreen(onBack: () -> Unit) {
    val pro = rememberContainer().pro
    val activity = LocalContext.current.findActivity()
    val scope = rememberCoroutineScope()
    val isPro by pro.isPro.collectAsStateWithLifecycle()
    val price by pro.price.collectAsStateWithLifecycle()
    val message by pro.message.collectAsStateWithLifecycle()
    val working by pro.working.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        pro.dismissMessage()
        pro.loadPrice()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.pro_title)) },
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
            if (isPro) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = RiyasakhiColors.status.ok)
                    Text(stringResource(R.string.pro_active_title), style = MaterialTheme.typography.headlineSmall)
                    Text(stringResource(R.string.pro_active_body))
                }
            } else {
                Text(stringResource(R.string.pro_headline), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            }

            Text(stringResource(R.string.pro_adds), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
            listOf(R.string.pro_feature_bikes, R.string.pro_feature_pdf, R.string.pro_feature_photos).forEach {
                Text(stringResource(R.string.pro_feature_line, stringResource(it)))
            }
            Text(stringResource(R.string.pro_free_note), style = MaterialTheme.typography.bodySmall)

            if (!isPro) {
                Text(
                    price?.let { stringResource(R.string.pro_price_once, it) } ?: stringResource(R.string.pro_price_unavailable),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Button(
                    onClick = { if (activity != null) scope.launch { pro.buy(activity) } },
                    enabled = !working && activity != null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                ) { Text(stringResource(R.string.pro_buy), style = MaterialTheme.typography.titleLarge) }
            }

            OutlinedButton(
                onClick = { scope.launch { pro.restore() } },
                enabled = !working,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.pro_restore)) }

            if (working) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))

            message?.let { Text(stringResource(messageRes(it)), style = MaterialTheme.typography.bodyLarge) }
        }
    }
}

private fun messageRes(message: ProMessage): Int = when (message) {
    ProMessage.PURCHASED -> R.string.pro_msg_purchased
    ProMessage.PENDING -> R.string.pro_msg_pending
    ProMessage.UNAVAILABLE -> R.string.pro_msg_unavailable
    ProMessage.FAILED -> R.string.pro_msg_failed
    ProMessage.RESTORED -> R.string.pro_msg_restored
    ProMessage.NOTHING_TO_RESTORE -> R.string.pro_msg_nothing_to_restore
}
