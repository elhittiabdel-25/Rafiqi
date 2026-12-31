package com.ael.rafiqi

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** The words to practise, then every recitation. A tap opens those ayahs to recite them. */
@Composable
internal fun History(reciter: Reciter, modifier: Modifier, open: (Title, IntRange) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val history = reciter.history
    val weak = remember(history) { history.weakest().take(20) }
    val locale = LocalConfiguration.current.locales[0]
    val date = remember(locale) { // 0-9 in every language
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.Builder().setLocale(locale).setUnicodeLocaleKeyword("nu", "latn").build())
    }
    var clearing by remember { mutableStateOf(false) }
    val row = Modifier.widthIn(max = 560.dp).fillMaxWidth()
    LazyColumn(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        item { Text(stringResource(R.string.history), row.padding(20.dp), color = colors.onBackground, style = MaterialTheme.typography.headlineSmall) }
        if (history.isEmpty()) item { Text(stringResource(R.string.history_empty), row.padding(horizontal = 20.dp), color = colors.onSurfaceVariant) }
        if (weak.isNotEmpty()) item {
            Column(row.padding(horizontal = 20.dp, vertical = 8.dp), Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.to_practise), color = colors.error, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.to_practise_note), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                val text = stringResource(R.string.to_practise) + " (" + stringResource(R.string.app_name) + ")\n\n" + weak.map { w ->
                    val title = reciter.titles[w.surah - 1]
                    "${title.number}. ${title.shown()} · ${stringResource(R.string.ayah, w.words[0].ayah)}\n${w.words.joinToString(" ") { it.word }}\n${stringResource(R.string.missed_times, w.times, w.of)}"
                }.joinToString("\n\n")
                val context = LocalContext.current
                TextButton({ context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)) }, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(0.dp)) {
                    Text(stringResource(R.string.send_to_teacher))
                }
            }
        }
        items(weak) { Practise(it, reciter, row, true, open) }
        if (history.isNotEmpty()) item { Text(stringResource(R.string.recitations), row.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 4.dp), color = colors.primary, style = MaterialTheme.typography.titleMedium) }
        items(history) { past ->
            val title = reciter.titles[past.surah - 1]
            Column(row.clickable { open(title, past.ayahs) }.padding(horizontal = 20.dp, vertical = 10.dp)) {
                Text("${title.number}. ${title.shown()} · ${ayahs(past.ayahs)}", color = colors.onBackground, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${stringResource(R.string.words_heard, past.heard, past.last - past.first + 1)} · ${stringResource(R.string.to_check_count, past.missed.size)}",
                    color = if (past.missed.isEmpty()) colors.primary else colors.error, style = MaterialTheme.typography.bodyMedium,
                )
                Text(date.format(Date(past.time)), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (history.isNotEmpty()) item { TextButton({ clearing = true }, Modifier.padding(16.dp).heightIn(min = 48.dp)) { Text(stringResource(R.string.clear_history), color = colors.error) } }
    }
    if (clearing) AlertDialog(
        { clearing = false },
        confirmButton = { TextButton({ clearing = false; reciter.clearHistory() }) { Text(stringResource(R.string.clear), color = colors.error) } },
        dismissButton = { TextButton({ clearing = false }) { Text(stringResource(R.string.close)) } },
        text = { Text(stringResource(R.string.clear_question)) },
    )
}

/** Words to practise. A tap opens the ayahs around them. */
@Composable
internal fun Practise(weak: Weak, reciter: Reciter, modifier: Modifier, enabled: Boolean, open: (Title, IntRange) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val title = reciter.titles[weak.surah - 1]
    val ayah = weak.words[0].ayah
    Row(
        modifier.clickable(enabled) { open(title, maxOf(1, ayah - 1)..minOf(title.ayahs, ayah + 1)) }.heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 8.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("${title.number}. ${title.shown()}", color = colors.onBackground, style = MaterialTheme.typography.titleMedium)
            Text("${stringResource(R.string.ayah, ayah)} · ${stringResource(R.string.missed_times, weak.times, weak.of)}", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        Arabic(weak.words.joinToString(" ") { it.word }, 24, colors.error, Modifier.weight(1f), farSide())
    }
}
