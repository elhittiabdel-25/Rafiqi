package com.ael.rafiqi

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.ael.rafiqi.Reciter.State
import dev.tilawa.WordRef
import java.io.File
import java.util.Locale
import kotlinx.coroutines.flow.first

class MainActivity : ComponentActivity() {
    private val reciter: Reciter by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // tools/try_app.py recites to a debug build with a recording: --es clip <file in the app's own folder>
        val clip = intent.getStringExtra("clip")?.takeIf { applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 }
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Night else Day) {
                Screen(reciter)
                if (clip != null) LaunchedEffect(Unit) {
                    snapshotFlow { reciter.state }.first { it == State.Ready }
                    if (!reciter.done) reciter.start(File(filesDir, clip))
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) reciter.stop() // Android silences the microphone of an app in the background
    }
}

// primary: recited, error: a word to check, tertiary: a sound to check, onSurfaceVariant: not recited yet
private val Day = lightColorScheme(
    primary = Color(0xFF1B6E3C), onPrimary = Color.White, primaryContainer = Color(0xFFD8EBD9),
    error = Color(0xFFB3261E), errorContainer = Color(0xFFFBE0DC),
    tertiary = Color(0xFF7A4700), tertiaryContainer = Color(0xFFFCE7C6),
    background = Color(0xFFFAF6EC), onBackground = Color(0xFF2B2A27), onSurfaceVariant = Color(0xFF6B665A), outlineVariant = Color(0xFFDDD5C3),
)
private val Night = darkColorScheme(
    primary = Color(0xFF7FD69B), onPrimary = Color(0xFF07331A), primaryContainer = Color(0xFF1D3B29),
    error = Color(0xFFFFA39A), errorContainer = Color(0xFF4A1F1B),
    tertiary = Color(0xFFF3BE6B), tertiaryContainer = Color(0xFF45300F),
    background = Color(0xFF14171A), onBackground = Color(0xFFE9E4D8), onSurfaceVariant = Color(0xFFA39D90), outlineVariant = Color(0xFF34383C),
)

private val Quran = FontFamily(Font(R.font.amiri_quran))

@Composable
private fun Screen(reciter: Reciter) {
    val colors = MaterialTheme.colorScheme
    val listening = reciter.state == State.Listening
    var denied by remember { mutableStateOf(false) }
    val askForMicrophone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        if (granted) reciter.start()
    }
    val view = LocalView.current
    DisposableEffect(listening) {
        view.keepScreenOn = listening
        onDispose { view.keepScreenOn = false }
    }
    val scroll = rememberScrollState()
    LaunchedEffect(reciter.done, scroll.maxValue) { scroll.animateScrollTo(if (reciter.done) scroll.maxValue else 0) } // the result, once it is there
    Column(
        Modifier.fillMaxSize().background(colors.background).safeDrawingPadding().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.weight(1f).widthIn(max = 560.dp).verticalScroll(scroll).padding(vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Arabic(BASMALA, 24, colors.onBackground, Modifier.fillMaxWidth())
            Surah(reciter.take, listening)
            if (reciter.done) Result(reciter)
            Credits()
        }
        val problem = if (denied) "Rafiqi needs the microphone to hear you. You can allow it in the phone's settings for Rafiqi." else reciter.problem
        Text(
            problem ?: when (reciter.state) {
                State.Loading -> "Getting ready to listen…"
                State.Opening -> "Opening the microphone…"
                State.Listening -> reciter.take.at?.let { "Listening: ayah ${it.ayah} of ${AYAHS.size}" } ?: "Listening. Start reciting Ad-Duha."
                State.Finishing -> "Checking the last words…"
                else -> "Tap the button, then recite Ad-Duha."
            },
            Modifier.padding(vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
            color = if (problem == null) colors.onSurfaceVariant else colors.error,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = {
                when (reciter.state) {
                    State.Listening -> reciter.stop()
                    State.Failed -> reciter.load()
                    else -> askForMicrophone.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            modifier = Modifier.padding(bottom = 16.dp).widthIn(max = 560.dp).fillMaxWidth().heightIn(min = 60.dp),
            enabled = reciter.state in setOf(State.Ready, State.Listening, State.Failed),
            shape = RoundedCornerShape(16.dp),
            colors = if (listening) ButtonDefaults.buttonColors(colors.onBackground, colors.background) else ButtonDefaults.buttonColors(),
        ) {
            Text(
                when {
                    listening -> "Stop"
                    reciter.state == State.Failed -> "Try again"
                    reciter.done -> "Recite again"
                    else -> "Start"
                },
                style = MaterialTheme.typography.titleLarge,
            )
        }
    }
}

/** The surah: words not heard yet are grey, recited ones green, and the ones to check stand on a red or amber patch. */
@Composable
private fun Surah(take: Take, listening: Boolean) {
    val colors = MaterialTheme.colorScheme
    val alerts = take.toCheck.sortedBy { it.isWord } // on one word, a word alert covers a sound alert
    val ink = alerts.flatMap { a -> a.words.map { it to a.color() } }.toMap()
    val places = HashMap<WordRef, IntRange>()
    val text = buildAnnotatedString {
        AYAHS.forEachIndexed { a, words ->
            words.forEachIndexed { w, word ->
                val ref = WordRef(SURAH, a + 1, w + 1)
                places[ref] = length until length + word.length
                withStyle(SpanStyle(ink[ref] ?: if (ref in take.recited) colors.primary else colors.onSurfaceVariant)) { append(word) }
                append(if (w < words.lastIndex) " " else "\u00A0") // keeps the ayah's number on the line of its last word
            }
            appendInlineContent("${a + 1}", "(${a + 1})")
            append(" ")
        }
    }
    val patches = listOfNotNull(take.at?.takeIf { listening }?.let { listOf(it) to colors.primaryContainer }) + alerts.map { it.words to it.background() }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(take.at) { // the line being read stays on the screen, with the next one under it
        val line = take.at?.let { layout?.getBoundingBox(places.getValue(it).first) }
        if (listening && line != null) view.bringIntoView(line.copy(bottom = line.bottom + line.height))
    }
    Text(
        text,
        Modifier.fillMaxWidth().bringIntoViewRequester(view).drawBehind { layout?.let { for ((words, color) in patches) patch(it, words.map { w -> places.getValue(w) }, color) } },
        inlineContent = AYAHS.indices.associate { "${it + 1}" to ayahNumber(it + 1) },
        onTextLayout = { layout = it },
        style = TextStyle(fontFamily = Quran, fontSize = 30.sp, lineHeight = 64.sp, textAlign = TextAlign.Center, textDirection = TextDirection.Rtl),
    )
}

/** One rounded patch behind neighbouring words, on each line they are on. */
private fun DrawScope.patch(layout: TextLayoutResult, words: List<IntRange>, color: Color) {
    val boxes = words.map { layout.getPathForRange(it.first, it.last + 1).getBounds() }
    for (line in boxes.groupBy { it.top }.values) {
        val left = line.minOf { it.left } - 6.dp.toPx()
        val top = line[0].top + 13.dp.toPx() // the letters sit low in a line this tall
        drawRoundRect(color, Offset(left, top), Size(line.maxOf { it.right } + 6.dp.toPx() - left, line[0].bottom + 2.dp.toPx() - top), CornerRadius(12.dp.toPx()))
    }
}

private fun ayahNumber(n: Int) = InlineTextContent(Placeholder(1.em, 1.em, PlaceholderVerticalAlign.TextCenter)) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().border(1.dp, colors.onSurfaceVariant, CircleShape), Alignment.Center) {
        Text("$n", color = colors.onSurfaceVariant, fontSize = 12.sp, lineHeight = 12.sp)
    }
}

@Composable
private fun Result(reciter: Reciter) {
    val colors = MaterialTheme.colorScheme
    val take = reciter.take
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider(color = colors.outlineVariant)
        Text("${take.recited.size} of ${WORDS.size} words heard", color = colors.onBackground, style = MaterialTheme.typography.titleLarge)
        Text(
            when {
                take.recited.isEmpty() -> "Try closer to the phone, or a little louder."
                take.toCheck.isEmpty() -> "Nothing to check."
                else -> "Check these again. Rafiqi can be wrong."
            },
            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
        )
        for (alert in take.toCheck) Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Column {
                Text(alert.label, color = alert.color(), style = MaterialTheme.typography.titleMedium)
                Text("Ayah ${alert.words.first().ayah}", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                if (alert.heard.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Sounded like ", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    Arabic(alert.heard, 18, colors.onSurfaceVariant, Modifier)
                }
            }
            Arabic(alert.words.joinToString(" ") { AYAHS[it.ayah - 1][it.word - 1] }, 24, alert.color(), Modifier.weight(1f).padding(start = 16.dp), TextAlign.Right)
        }
        if (take.at != null) Text(
            "Slowest reaction on this phone: ${String.format(Locale.ROOT, "%.1f", reciter.slowestMs / 1000f)} s",
            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
        )
        val context = LocalContext.current
        OutlinedButton({ context.share(reciter.recording()) }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(16.dp)) {
            Text("Share this recitation", color = colors.onBackground)
        }
    }
}

private fun Context.share(recording: File) = startActivity(
    Intent.createChooser(
        Intent(Intent.ACTION_SEND).setType("audio/wav").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(this, "$packageName.shared", recording)),
        null,
    ),
)

@Composable
private fun Arabic(text: String, size: Int, color: Color, modifier: Modifier, align: TextAlign = TextAlign.Center) = Text(
    text, modifier, color = color,
    style = TextStyle(fontFamily = Quran, fontSize = size.sp, lineHeight = (size * 2).sp, textAlign = align, textDirection = TextDirection.Rtl),
)

@Composable
private fun Credits() {
    val link = TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline))
    Text(
        buildAnnotatedString {
            append("Your voice stays on this phone unless you share it. Quran text: ")
            withLink(LinkAnnotation.Url("https://tanzil.net", link)) { append("Tanzil Project") }
            append(". Listening: ")
            withLink(LinkAnnotation.Url("https://tilawa.dev", link)) { append("Tilawa") }
            append(".")
        },
        Modifier.fillMaxWidth().padding(top = 8.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
    )
}

private val Alert.isWord get() = kind != "vowel"

private val Alert.label
    get() = when (kind) {
        "left_out" -> if (words.size == 1) "Left out?" else "Skipped?"
        "word" -> "Different word?"
        else -> "Vowel?"
    }

@Composable
private fun Alert.color() = if (isWord) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary

@Composable
private fun Alert.background() = if (isWord) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer
