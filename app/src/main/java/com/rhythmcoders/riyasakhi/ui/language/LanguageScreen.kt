package com.rhythmcoders.riyasakhi.ui.language

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rhythmcoders.riyasakhi.R

private data class LanguageOption(val tag: String, val nameRes: Int)

private val options = listOf(
    LanguageOption("si", R.string.language_name_si),
    LanguageOption("ta", R.string.language_name_ta),
    LanguageOption("en", R.string.language_name_en),
)

/** First launch only. [defaultTag] (BuildConfig.DEFAULT_LANGUAGE) is shown as the filled button. */
@Composable
fun LanguageScreen(defaultTag: String, onChosen: (String) -> Unit) {
    Scaffold { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.language_title), style = MaterialTheme.typography.headlineSmall)
            options.forEach { option ->
                val modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
                val label = stringResource(option.nameRes)
                if (option.tag == defaultTag) {
                    Button(onClick = { onChosen(option.tag) }, modifier = modifier) {
                        Text(label, style = MaterialTheme.typography.titleLarge)
                    }
                } else {
                    OutlinedButton(onClick = { onChosen(option.tag) }, modifier = modifier) {
                        Text(label, style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
    }
}
