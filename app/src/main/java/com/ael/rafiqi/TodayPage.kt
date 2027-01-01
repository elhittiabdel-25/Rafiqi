package com.ael.rafiqi

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.util.Locale

/** The first screen: what to recite today, so that the reader only has to tap. [recite]: shows the page to recite on. */
@Composable
internal fun Today(reciter: Reciter, modifier: Modifier, recite: () -> Unit, chooseToLearn: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val history = reciter.history
    val today = today()
    val ready = reciter.state == Reciter.State.Ready
    val reviews = remember(reciter.memory, reciter.titles, today) { if (reciter.titles.isEmpty()) emptyList() else reciter.memory.reviews(reciter.titles, today) }
    val weak = remember(history) { history.weakest().take(3) }
    val done = remember(history, today) { history.ayahsOn(today) }
    val streak = remember(history, today) { history.streak(today) }
    var setting by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    val row = Modifier.widthIn(max = 560.dp).fillMaxWidth()
    LazyColumn(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        item {
            Column(row.padding(20.dp), Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.today), color = colors.onBackground, style = MaterialTheme.typography.headlineMedium)
                LinearProgressIndicator({ minOf(1f, done / reciter.goal.toFloat()) }, Modifier.fillMaxWidth().heightIn(min = 8.dp), trackColor = colors.primaryContainer)
                Text(
                    if (done >= reciter.goal) stringResource(R.string.goal_reached) else stringResource(R.string.goal_progress, done, reciter.goal),
                    color = colors.onBackground, style = MaterialTheme.typography.bodyLarge,
                )
                if (streak > 1) Text(stringResource(R.string.streak, streak), color = colors.primary, style = MaterialTheme.typography.titleMedium)
                if (reciter.problem != null) Text(reciter.problem!!, color = colors.error) else if (!ready) Text(stringResource(R.string.getting_ready), color = colors.onSurfaceVariant)
            }
        }
        item {
            val minutes = maxOf(1, reviews.sumOf { it.words } / 40)
            Heading(
                stringResource(R.string.review),
                if (reviews.isNotEmpty()) stringResource(R.string.review_note, minutes) else stringResource(if (reciter.memory.isEmpty()) R.string.review_start else R.string.review_none), row,
            )
        }
        items(reviews) { Entry(row, ready, it.title, ayahs(it.ayahs)) { reciter.review(it.title, it.ayahs); recite() } }
        item {
            val lesson = reciter.lesson
            Heading(stringResource(R.string.learn), if (lesson == null) stringResource(R.string.learn_note) else null, row)
            if (lesson != null && reciter.titles.isNotEmpty()) {
                val title = reciter.titles[lesson.surah - 1]
                Entry(row, ready, title, stringResource(R.string.go_on_with, ayahs(lesson.unit(title)))) { reciter.learn(lesson); recite() }
            }
            Column(row.padding(horizontal = 20.dp)) { TextButton(chooseToLearn, Modifier.heightIn(min = 48.dp), enabled = ready, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.learn_choose)) } }
        }
        if (weak.isNotEmpty()) item { Heading(stringResource(R.string.to_practise), null, row) }
        items(weak) { Practise(it, reciter, row, ready) { title, ayahs -> reciter.open(title, ayahs); recite() } }
        item {
            Column(row.padding(horizontal = 20.dp, vertical = 12.dp)) {
                TextButton({ setting = true }, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.goal_and_reminder)) }
                TextButton({ reciter.guide = Guide.Welcome }, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.how_it_works)) }
                TextButton({ choosing = true }, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(0.dp)) { Text(LANGUAGE) }
                if (reciter.improve.code != null) TextButton({ sent = true }, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.sent_title)) }
            }
        }
    }
    if (setting) Goal(reciter) { setting = false }
    if (sent) SentRecitations(reciter.improve) { sent = false }
    if (choosing) AlertDialog(
        { choosing = false }, confirmButton = { TextButton({ choosing = false }) { Text(stringResource(R.string.close)) } },
        title = { Text(LANGUAGE) }, text = { Languages() },
    )
}

@Composable
private fun Heading(text: String, note: String?, modifier: Modifier) = Column(modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp), Arrangement.spacedBy(4.dp)) {
    Text(text, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
    if (note != null) Text(note, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun Entry(modifier: Modifier, enabled: Boolean, title: Title, note: String, open: () -> Unit) =
    Row(modifier.clickable(enabled, onClick = open).heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("${title.number}. ${title.shown()}", color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleMedium)
            Text(note, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        if (title.shown() != title.arabic) Arabic(title.arabic, 22, MaterialTheme.colorScheme.onBackground, Modifier)
    }

/** The number of ayahs a day, and the reminder with its time. */
@Composable
private fun Goal(reciter: Reciter, close: () -> Unit) {
    val context = LocalContext.current
    val before = remember { Reminder.time(context) }
    var on by rememberSaveable { mutableStateOf(before != null) }
    var hour by rememberSaveable { mutableStateOf("${(before ?: DEFAULT) / 60}") }
    var minute by rememberSaveable { mutableStateOf(String.format(Locale.ROOT, "%02d", (before ?: DEFAULT) % 60)) }
    val time = hour.toIntOrNull()?.takeIf { it in 0..23 }?.let { h -> minute.toIntOrNull()?.takeIf { it in 0..59 }?.let { h * 60 + it } }
    var blocked by remember { mutableStateOf(before != null && !context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed -> blocked = !allowed }
    AlertDialog(
        close,
        confirmButton = { TextButton({ Reminder.set(context, if (on) time else null); close() }, enabled = !on || time != null) { Text(stringResource(R.string.ok)) } },
        title = { Text(stringResource(R.string.goal_and_reminder)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.goal_question))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (ayahs in listOf(3, 5, 10, 20)) FilterChip(reciter.goal == ayahs, { reciter.goal = ayahs }, { Text("$ayahs") })
                }
                Text(stringResource(R.string.rest_note), style = MaterialTheme.typography.bodyMedium)
                Row(
                    Modifier.fillMaxWidth().toggleable(on, role = Role.Switch) {
                        on = it
                        if (it && Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else blocked = it && !context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
                    }.heightIn(min = 48.dp),
                    Arrangement.SpaceBetween, Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.reminder))
                    Switch(on, null)
                }
                if (on) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Number(hour, R.string.hour, hour.toIntOrNull() !in 0..23, Modifier.weight(1f)) { hour = it }
                    Number(minute, R.string.minute, minute.toIntOrNull() !in 0..59, Modifier.weight(1f)) { minute = it }
                }
                if (on && blocked) TextButton({ context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }) {
                    Text(stringResource(R.string.reminder_blocked), color = MaterialTheme.colorScheme.error)
                }
            }
        },
    )
}

private const val DEFAULT = 7 * 60 + 30
private const val LANGUAGE = "اللغة · Language" // in both, for those who can't read the one they are in
