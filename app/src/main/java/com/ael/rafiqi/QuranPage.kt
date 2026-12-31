package com.ael.rafiqi

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** How much of a surah is held: [known] of its ayahs, how fresh they are (1: none is late for its review), and how many are [due]. */
private class Held(val known: Int, val fresh: Float, val due: Int)

/** The 114 surahs, each filled as far as it is known by heart, and paler when its review is late. */
@Composable
internal fun MyQuran(reciter: Reciter, modifier: Modifier, history: () -> Unit, recite: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val today = today()
    val held = remember(reciter.memory, today) {
        reciter.memory.mapValues { (_, ayahs) ->
            val known = ayahs.values.filter { it.known }
            Held(known.size, if (known.isEmpty()) 1f else known.map { it.freshness(today) }.average().toFloat(), ayahs.values.count { it.due <= today })
        }
    }
    var open by remember { mutableStateOf<Title?>(null) }
    LazyVerticalGrid(GridCells.Adaptive(72.dp), modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(stringResource(R.string.my_quran), Modifier.weight(1f), color = colors.onBackground, style = MaterialTheme.typography.headlineMedium)
                    TextButton(history, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.history)) }
                }
                Text(stringResource(R.string.by_heart_count, held.values.sumOf { it.known }), color = colors.primary, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.my_quran_note), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
        // The surahs that are begun come first: most people know the short ones at the end of the Quran.
        val (begun, others) = reciter.titles.partition { (held[it.number]?.known ?: 0) > 0 }
        for ((heading, titles) in listOf(null to begun, R.string.other_surahs to others)) {
            if (heading != null && begun.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Text(stringResource(heading), Modifier.padding(top = 12.dp), color = colors.onSurfaceVariant, style = MaterialTheme.typography.titleMedium) }
            items(titles) { title -> Cell(title, held[title.number]) { open = title } }
        }
    }
    open?.let { title ->
        val part = held[title.number]
        val context = LocalContext.current
        val ready = reciter.state == Reciter.State.Ready
        AlertDialog(
            { open = null },
            confirmButton = { TextButton({ open = null; reciter.review(title); recite() }, enabled = ready) { Text(stringResource(R.string.recite_by_heart)) } },
            dismissButton = { TextButton({ open = null; reciter.learn(Lesson(title.number, 1, title.ayahs)); recite() }, enabled = ready) { Text(stringResource(R.string.learn)) } },
            title = { Text("${title.number}. ${title.shown()}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.known_ayahs, part?.known ?: 0, title.ayahs))
                    if (part != null && part.due > 0) Text(stringResource(R.string.due_ayahs, part.due))
                    if (part?.known == title.ayahs) TextButton({ context.shareCard(title) }, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.share_card)) }
                }
            },
        )
    }
}

/** A surah: its number and name over as much green as is known of it. */
@Composable
private fun Cell(title: Title, part: Held?, open: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val share = (part?.known ?: 0) / title.ayahs.toFloat()
    val name = title.shown()
    val described = "${title.number}. $name. " + stringResource(R.string.known_ayahs, part?.known ?: 0, title.ayahs)
    Box(
        Modifier.height(72.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, colors.outlineVariant, RoundedCornerShape(12.dp)).clickable(onClick = open)
            .clearAndSetSemantics { contentDescription = described; onClick { open(); true } },
    ) {
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(share).background(colors.primary.copy(alpha = .45f * (part?.fresh ?: 1f))))
        Column(Modifier.fillMaxSize().padding(4.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Text("${title.number}", color = colors.onBackground, style = MaterialTheme.typography.titleMedium)
            Text(name, color = colors.onBackground, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }
}
