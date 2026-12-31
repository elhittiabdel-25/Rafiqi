package com.ael.rafiqi

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** One screen of the guide: a picture made of the app's own parts, a title and a few words. */
private enum class Lead(val title: Int, val text: Int) {
    Recite(R.string.guide_recite, R.string.guide_recite_text), Correct(R.string.guide_correct, R.string.guide_correct_text),
    Today(R.string.guide_today, R.string.guide_today_text), Quran(R.string.guide_quran, R.string.guide_quran_text),
    Learn(R.string.guide_learn, R.string.guide_learn_text), Goal(R.string.guide_goal, R.string.guide_goal_text),
}

enum class Guide { Welcome, New }

@Composable
internal fun GuidePage(guide: Guide, close: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val leads = if (guide == Guide.Welcome) Lead.entries else listOf(Lead.Today, Lead.Quran, Lead.Learn, Lead.Goal)
    var at by rememberSaveable(guide) { mutableIntStateOf(0) }
    val lead = leads[at]
    BackHandler { if (at > 0) at-- else close() }
    Column(Modifier.fillMaxSize().background(colors.background).safeDrawingPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.widthIn(max = 560.dp).fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(stringResource(if (guide == Guide.Welcome) R.string.welcome else R.string.whats_new), color = colors.primary, style = MaterialTheme.typography.titleLarge)
            TextButton(close, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.skip)) }
        }
        Column(
            Modifier.weight(1f).widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 24.dp).semantics { liveRegion = LiveRegionMode.Polite },
            Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().heightIn(min = 220.dp).clip(RoundedCornerShape(24.dp)).background(colors.primaryContainer.copy(alpha = .5f)).padding(20.dp).clearAndSetSemantics {}, Alignment.Center) { Picture(lead) }
            if (guide == Guide.Welcome && at == 0) Languages()
            Text(stringResource(lead.title), color = colors.onBackground, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(stringResource(lead.text), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        }
        Row(Modifier.padding(vertical = 16.dp).clearAndSetSemantics {}, Arrangement.spacedBy(8.dp)) {
            for (i in leads.indices) Box(Modifier.size(8.dp).clip(CircleShape).background(if (i == at) colors.primary else colors.outlineVariant))
        }
        Button({ if (at < leads.lastIndex) at++ else close() }, Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(16.dp)) {
            Text(stringResource(if (at < leads.lastIndex) R.string.next else R.string.begin), style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun Picture(lead: Lead) {
    val colors = MaterialTheme.colorScheme
    @Composable
    fun word(text: String, state: Char) = Box(
        Modifier.clip(RoundedCornerShape(12.dp)).background(if (state == 'r') colors.errorContainer else if (state == 'g') colors.primaryContainer else colors.background).padding(horizontal = 10.dp),
    ) { Arabic(if (state == '_') "\u00A0\u00A0\u00A0\u00A0\u00A0\u00A0" else text, 28, if (state == 'r') colors.error else if (state == ' ') colors.onSurfaceVariant else colors.primary, Modifier) }
    @Composable
    fun line(vararg words: Pair<String, Char>) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
        // the first word stands on the right, whatever side the phone's language starts from
        for ((text, state) in if (farSide() == TextAlign.Left) words.toList() else words.reversed()) word(text, state)
    }
    @Composable
    fun arrow() = Text("↓", color = colors.onSurfaceVariant, style = MaterialTheme.typography.headlineSmall)
    val (a, b, c, d) = listOf("قُلْ", "هُوَ", "ٱللَّهُ", "أَحَدٌ") // 112:1
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (lead) {
            Lead.Recite -> { line(a to 'g', b to 'g', c to ' ', d to ' '); arrow(); line(a to 'g', b to 'g', c to 'g', d to 'r') }
            Lead.Correct -> { line(a to 'g', b to 'g', c to 'g', d to 'r'); arrow(); line(a to 'g', b to 'g', c to 'g', d to 'g') }
            Lead.Today -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                for ((i, days) in listOf(1, 3, 7, 30).withIndex()) Box(Modifier.size((44 + 8 * i).dp).clip(CircleShape).background(colors.primary.copy(alpha = .4f + .2f * i)), Alignment.Center) {
                    Text("$days", color = if (i < 1) colors.onBackground else colors.onPrimary, style = MaterialTheme.typography.titleMedium)
                }
            }
            Lead.Quran -> for (shares in listOf(listOf(1f, .6f, 0f, .3f), listOf(0f, 1f, 1f, 0f), listOf(.8f, 1f, 1f, 1f))) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (share in shares) Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(colors.background).border(1.dp, colors.outlineVariant, RoundedCornerShape(10.dp)), Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight(share).background(colors.primary.copy(alpha = .45f)))
                }
            }
            Lead.Learn -> { line(a to ' ', b to ' ', c to ' ', d to ' '); arrow(); line(a to 'g', b to '_', c to 'g', d to '_'); arrow(); line(a to '_', b to '_', c to '_', d to '_') }
            Lead.Goal -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (day in 0..6) Box(Modifier.size(34.dp).clip(CircleShape).background(if (day == 4) colors.background else colors.primary).border(1.dp, colors.primary, CircleShape), Alignment.Center) {
                    Text(if (day == 4) "–" else "✓", color = if (day == 4) colors.onSurfaceVariant else colors.onPrimary)
                }
            }
        }
    }
}
