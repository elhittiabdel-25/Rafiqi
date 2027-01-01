package com.ael.rafiqi

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.ael.rafiqi.Reciter.State
import java.io.File
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val reciter: Reciter by viewModels()

    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.inLanguage())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.layoutDirection = resources.configuration.layoutDirection // the phone's own may be the other one
        enableEdgeToEdge()
        // tools/try_app.py recites to a debug build with a recording: --es clip <file in the app's own folder>, --ez lesson true for the lesson
        val clip = intent.getStringExtra("clip")?.takeIf { applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 }
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Night else Day) {
                Screen(reciter, clip != null)
                if (clip != null) LaunchedEffect(Unit) {
                    snapshotFlow { reciter.state }.first { it == State.Ready }
                    if (intent.getBooleanExtra("lesson", false)) reciter.lesson?.let(reciter::learn)
                    snapshotFlow { reciter.take }.first { it != null }
                    if (!reciter.done) reciter.start(File(filesDir, clip))
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (isChangingConfigurations) return
        reciter.stop() // Android silences the microphone of an app in the background
        reciter.listen.stop()
    }
}

// primary: recited, error: to check again, onSurfaceVariant: not recited yet
private val Day = lightColorScheme(
    primary = Color(0xFF1B6E3C), onPrimary = Color.White, primaryContainer = Color(0xFFD8EBD9),
    secondaryContainer = Color(0xFFD8EBD9), onSecondaryContainer = Color(0xFF2B2A27), surfaceContainerHigh = Color(0xFFFFFCF5),
    error = Color(0xFFB3261E), errorContainer = Color(0xFFFBE0DC),
    background = Color(0xFFFAF6EC), onBackground = Color(0xFF2B2A27), onSurfaceVariant = Color(0xFF6B665A), outlineVariant = Color(0xFFDDD5C3),
)
private val Night = darkColorScheme(
    primary = Color(0xFF7FD69B), onPrimary = Color(0xFF07331A), primaryContainer = Color(0xFF1D3B29),
    secondaryContainer = Color(0xFF1D3B29), onSecondaryContainer = Color(0xFFE9E4D8), surfaceContainerHigh = Color(0xFF22272B),
    error = Color(0xFFFFA39A), errorContainer = Color(0xFF4A1F1B),
    background = Color(0xFF14171A), onBackground = Color(0xFFE9E4D8), onSurfaceVariant = Color(0xFFA39D90), outlineVariant = Color(0xFF34383C),
)

private val Quran = FontFamily(Font(R.font.amiri_quran))

private enum class Page { Today, Recitation, MyQuran, Titles, ToLearn, History }

/** The three pages of the bar at the bottom. */
private val PAGES = listOf(
    Triple(Page.Today, R.string.today, R.drawable.ic_today), Triple(Page.Recitation, R.string.recite, R.drawable.ic_recite), Triple(Page.MyQuran, R.string.my_quran, R.drawable.ic_quran),
)

/** [clip]: a recording is about to be recited to the app, see [MainActivity.onCreate]. */
@Composable
private fun Screen(reciter: Reciter, clip: Boolean) {
    var page by rememberSaveable { mutableStateOf(if (clip) Page.Recitation else Page.Today) }
    val take = reciter.take
    val busy = reciter.state in setOf(State.Opening, State.Listening, State.Finishing)
    val guide = reciter.guide
    if (guide != null && !clip) return GuidePage(guide, reciter::guided)
    if (page != Page.Today && !busy) BackHandler {
        page = when (page) { Page.Titles -> Page.Recitation; Page.History -> Page.MyQuran; else -> Page.Today }
    }
    val recite = { page = Page.Recitation }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(colors.background).safeDrawingPadding()) {
        val modifier = Modifier.weight(1f).fillMaxWidth()
        when {
            page == Page.Today -> Today(reciter, modifier, recite) { page = Page.ToLearn }
            page == Page.MyQuran -> MyQuran(reciter, modifier, { page = Page.History }, recite)
            page == Page.Titles && take != null -> Titles(reciter.titles, take.surah.title, modifier) { reciter.open(it); recite() }
            page == Page.ToLearn -> Titles(reciter.titles, take?.surah?.title, modifier) { reciter.learn(Lesson(it.number, 1, it.ayahs)); recite() }
            page == Page.History -> History(reciter, modifier) { title, ayahs -> reciter.open(title, ayahs); recite() }
            else -> Recitation(reciter, take, modifier) { page = Page.Titles }
        }
        // While reciting, the text gets the whole screen.
        if (!busy) NavigationBar(containerColor = colors.background, windowInsets = WindowInsets(0)) {
            for ((to, name, icon) in PAGES) NavigationBarItem(
                page == to || to == Page.Recitation && page == Page.Titles || to == Page.MyQuran && page == Page.History || to == Page.Today && page == Page.ToLearn,
                { page = to }, { Icon(painterResource(icon), null) }, label = { Text(stringResource(name)) },
                colors = NavigationBarItemDefaults.colors(selectedIconColor = colors.primary, selectedTextColor = colors.primary, indicatorColor = colors.primaryContainer),
            )
        }
    }
}

/** Its name in the language of the phone. */
@Composable
internal fun Title.shown() = stringResource(R.string.surah_name, name, arabic)

/** The list of surahs. */
@Composable
private fun Titles(titles: List<Title>, current: Title?, modifier: Modifier, choose: (Title) -> Unit) {
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        modifier,
        rememberLazyListState(maxOf(0, (current?.number ?: 1) - 4)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(titles) { title ->
            Row(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().clickable { choose(title) }.heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 8.dp),
                Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
            ) {
                Text("${title.number}", Modifier.widthIn(min = 28.dp), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                Column(Modifier.weight(1f)) {
                    Text(title.shown(), color = if (title == current) colors.primary else colors.onBackground, style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.ayah_count, title.ayahs), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
                if (title.shown() != title.arabic) Arabic(title.arabic, 22, colors.onBackground, Modifier)
            }
        }
    }
}

@Composable
private fun Recitation(reciter: Reciter, take: Take?, modifier: Modifier, choose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val listening = reciter.state == State.Listening
    val lesson = reciter.lesson.takeIf { reciter.learning }
    val hiding = when {
        reciter.done -> Hiding.None
        lesson != null -> if (lesson.step >= Step.Heart) Hiding.All else if (lesson.step == Step.Half) Hiding.Half else Hiding.None
        else -> if (reciter.hide) Hiding.All else Hiding.None
    }
    val passed = lesson != null && reciter.done && take?.perfect == true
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
    val list = rememberLazyListState()
    val surah = take?.surah
    val span = take?.span?.takeIf { reciter.done }
    // The result comes first, then only the part of the surah that was recited: nobody has to scroll through Al-Baqarah to find it.
    val all = remember(surah, take?.ayahs) { take?.let { it.surah.passages(it.ayahs) }.orEmpty() }
    val passages = all.filter { span == null || surah!!.ayahOf(span.first) <= it.last && it.first <= surah.ayahOf(span.last) }
    val basmala = if (surah == null || surah.title.number == 1 || surah.title.number == 9 || passages.first().first != 1) 0 else 1 // the first ayah of Al-Fatihah, not in At-Tawbah
    val report = if (take != null && reciter.done) take.toCheck.size + 2 else 0 // items above the text
    var chosen by remember(surah, reciter.done) { mutableStateOf<Int?>(null) } // the word of an alert that was tapped
    var asked by remember(surah, reciter.done) { mutableStateOf<Int?>(null) } // the word of the text that was tapped
    var corrected by remember(surah, listening) { mutableStateOf<Int?>(null) } // the word that was tapped just now, while reciting
    LaunchedEffect(corrected) { if (corrected != null) { delay(5000); corrected = null } }
    val scope = rememberCoroutineScope()
    val shown = if (listening) take?.at else chosen // the word to keep on the screen
    LaunchedEffect(surah, take?.ayahs, reciter.done) { list.scrollToItem(0) }
    LaunchedEffect(shown) {
        val item = shown?.let { report + basmala + passages.indexOfFirst { p -> surah!!.ayahOf(it) in p } }
        if (item != null && list.layoutInfo.visibleItemsInfo.none { it.index == item }) list.scrollToItem(item)
    }
    Column(
        modifier.padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (lesson != null) LessonHead(reciter, lesson, surah?.title) else Row(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            TextButton(choose, Modifier.weight(1f, fill = false).heightIn(min = 48.dp), enabled = reciter.state == State.Ready && surah != null, contentPadding = PaddingValues(0.dp)) {
                Text(
                    surah?.let { "${it.title.number}. ${it.title.shown()}" }.orEmpty(), Modifier.weight(1f, fill = false),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge,
                )
                Text(" ▾", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge)
            }
            Row(
                Modifier.toggleable(reciter.hide, role = Role.Switch) { reciter.hide = it }.heightIn(min = 48.dp).padding(start = 12.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.hide_words), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                Switch(reciter.hide, null)
            }
        }
        var choosing by remember { mutableStateOf(false) }
        var audio by remember { mutableStateOf(false) }
        if (lesson == null) Row(Modifier.widthIn(max = 560.dp).fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            TextButton({ choosing = true }, Modifier.weight(1f, fill = false).heightIn(min = 48.dp), enabled = reciter.state == State.Ready && surah != null, contentPadding = PaddingValues(0.dp)) {
                if (take != null) Text(ayahs(take.ayahs))
                Text(" ▾", Modifier.clearAndSetSemantics {})
            }
            TextButton({ reciter.learn(Lesson(surah!!.title.number, take.ayahs.first, take.ayahs.last)) }, Modifier.heightIn(min = 48.dp), enabled = reciter.state == State.Ready && surah != null, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.learn)) }
            TextButton({ audio = true }, Modifier.heightIn(min = 48.dp), enabled = reciter.state == State.Ready && surah != null, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.audio)) }
        }
        if (audio && surah != null) Audio(reciter, surah.title) { audio = false }
        if (choosing && take != null) Range(take, { choosing = false }) { reciter.open(take.surah.title, it); choosing = false }
        LazyColumn(Modifier.weight(1f).widthIn(max = 560.dp).fillMaxWidth(), list, PaddingValues(vertical = 12.dp)) {
            if (take != null) {
                if (reciter.done) {
                    item("result") { Result(take) }
                    items(take.toCheck, { it.words.first }) { alert -> Check(alert, reciter, take.surah, { reciter.correct(alert.words.first) }) { chosen = alert.words.first } }
                    item("share") { Share(reciter, take) }
                }
                if (basmala == 1) item("basmala") { Arabic(BASMALA, 24, colors.onBackground, Modifier.fillMaxWidth().padding(bottom = 16.dp)) }
                items(passages, { "${take.surah.title.number}:${it.first}" }) { ayahs -> Ayahs(ayahs, reciter, take.surah, hiding, shown, listening) { if (reciter.done) asked = it else { reciter.correct(it); corrected = it } } }
            }
            item { Credits() }
        }
        val problem = if (denied) stringResource(R.string.need_microphone) else reciter.problem
        val name = surah?.title?.shown().orEmpty()
        val below by remember(report) { derivedStateOf { report > 0 && list.firstVisibleItemIndex >= report } }
        if (below && problem == null) TextButton({ chosen = null; scope.launch { list.scrollToItem(0) } }, Modifier.padding(vertical = 4.dp).heightIn(min = 48.dp)) {
            Text(stringResource(R.string.back_to_result), style = MaterialTheme.typography.bodyLarge)
        } else Text(
            problem ?: when {
                reciter.state == State.Loading || surah == null -> stringResource(R.string.getting_ready)
                reciter.state == State.Opening -> stringResource(R.string.opening_microphone)
                listening && corrected != null -> corrected!!.let { at -> stringResource(if (take!!.toCheck.any { at in it.words }) R.string.now_mistake else R.string.now_right, surah[at]) }
                listening -> take?.at?.let { stringResource(R.string.listening_at, surah.ayahOf(it), surah.ayahs.size) + "\n" + stringResource(R.string.tap_to_correct) } ?: stringResource(R.string.listening, name)
                reciter.state == State.Finishing -> stringResource(R.string.checking)
                passed -> stringResource(R.string.well_recited)
                lesson != null && reciter.done -> stringResource(R.string.look_and_try)
                lesson != null -> stringResource(lesson.step.hint)
                reciter.learned -> stringResource(R.string.lesson_done, name)
                hiding == Hiding.All -> stringResource(R.string.tap_by_heart, name)
                else -> stringResource(R.string.tap, name)
            },
            Modifier.padding(vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
            color = if (problem == null) colors.onSurfaceVariant else colors.error,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        if (lesson != null && reciter.done) TextButton({ if (passed) askForMicrophone.launch(Manifest.permission.RECORD_AUDIO) else reciter.goOn() }, Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(if (passed) R.string.once_more else R.string.go_on_anyway))
        }
        val goesOn = passed || lesson?.step == Step.Listen
        Button(
            onClick = {
                when {
                    reciter.state == State.Listening -> reciter.stop()
                    reciter.state == State.Failed -> reciter.load()
                    goesOn -> reciter.goOn()
                    else -> askForMicrophone.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            modifier = Modifier.padding(bottom = 16.dp).widthIn(max = 560.dp).fillMaxWidth().heightIn(min = 60.dp),
            enabled = reciter.state == State.Failed || surah != null && reciter.state in setOf(State.Ready, State.Listening),
            shape = RoundedCornerShape(16.dp),
            colors = if (listening) ButtonDefaults.buttonColors(colors.onBackground, colors.background) else ButtonDefaults.buttonColors(),
        ) {
            Text(
                stringResource(
                    when {
                        listening -> R.string.stop
                        reciter.state == State.Failed -> R.string.try_again
                        goesOn -> R.string.next
                        reciter.done -> R.string.recite_again
                        else -> R.string.start
                    },
                ),
                style = MaterialTheme.typography.titleLarge,
            )
        }
    }
    asked?.let { at -> Correct(reciter, take ?: return@let, at, { asked = null }) { reciter.correct(at); asked = null } }
}

/** Where the lesson is, in place of the choices that a recitation has. The step to listen has its buttons here. */
@Composable
private fun LessonHead(reciter: Reciter, lesson: Lesson, title: Title?) {
    val colors = MaterialTheme.colorScheme
    val unit = title?.let { lesson.unit(it) } ?: return
    val steps = if (lesson.ayah > lesson.from) Step.entries else Step.entries - Step.Join
    Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("${title.number}. ${title.shown()} · ${ayahs(unit)}", Modifier.weight(1f), color = colors.onBackground, style = MaterialTheme.typography.titleMedium)
            TextButton({ reciter.open(title, lesson.from..lesson.to) }, Modifier.heightIn(min = 48.dp), enabled = reciter.state == State.Ready) { Text(stringResource(R.string.leave_lesson)) }
        }
        LinearProgressIndicator({ (steps.indexOf(lesson.step) + 1) / steps.size.toFloat() }, Modifier.fillMaxWidth(), trackColor = colors.primaryContainer)
        Text(stringResource(R.string.step_of, steps.indexOf(lesson.step) + 1, steps.size), color = colors.primary, style = MaterialTheme.typography.bodyMedium)
        if (lesson.step == Step.Listen) for (ayah in unit) Hear(reciter, ayah)
    }
}

private val Step.hint get() = when (this) {
    Step.Listen -> R.string.step_listen
    Step.Read -> R.string.step_read
    Step.Half -> R.string.step_half
    Step.Heart -> R.string.step_heart
    Step.Join -> R.string.step_join
}

/** Asks about a word that was tapped in the text: the reader knows better than Rafiqi. */
@Composable
private fun Correct(reciter: Reciter, take: Take, at: Int, close: () -> Unit, correct: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val red = take.toCheck.find { at in it.words }
    val right = take.saidRight.find { at in it.words }
    AlertDialog(
        close,
        confirmButton = {
            TextButton(correct) { Text(stringResource(when { red?.kind == "mine" -> R.string.remove_mark; red != null -> R.string.said_right; right != null -> R.string.mark_again; else -> R.string.my_mistake })) }
        },
        dismissButton = { TextButton(close) { Text(stringResource(R.string.close)) } },
        title = { Arabic(((red ?: right)?.words ?: at..at).joinToString(" ") { take.surah[it] }, 28, if (red == null) colors.primary else colors.error, Modifier.fillMaxWidth()) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                val said = when { red?.kind == "mine" -> R.string.you_marked; red != null -> R.string.rafiqi_marked; right != null -> R.string.you_said_right; else -> R.string.no_mistake_heard }
                Text(stringResource(R.string.ayah, take.surah.ayahOf(at)) + ". " + stringResource(said), textAlign = TextAlign.Center)
                Hear(reciter, take.surah.ayahOf(at))
            }
        },
    )
}

/** Plays an ayah as a reciter reads it. It needs the internet, so the user is told and asked first. */
@Composable
private fun Hear(reciter: Reciter, ayah: Int) {
    val listen = reciter.listen
    val number = reciter.number(ayah)
    val now = listen.state.takeIf { listen.ayah == number }
    val here = listen.has(number)
    var asking by remember { mutableStateOf(false) }
    TextButton(
        { if (now == Listen.State.Loading || now == Listen.State.Playing) listen.stop() else if (reciter.internet || here) listen.play(number) else asking = true },
        Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(0.dp),
    ) { Text(stringResource(when (now) { Listen.State.Loading -> R.string.hear_loading; Listen.State.Playing -> R.string.hear_stop; else -> if (here) R.string.hear_here else R.string.hear }, ayah)) }
    if (now == Listen.State.Failed) Text(stringResource(R.string.hear_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    if (asking) AlertDialog(
        { asking = false },
        confirmButton = { TextButton({ asking = false; reciter.internet = true; listen.play(number) }) { Text(stringResource(R.string.play)) } },
        dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.not_now)) } },
        title = { Text(stringResource(R.string.internet_title)) },
        text = { Text(stringResource(R.string.internet_text)) },
    )
}

/** Keeps the recitation of a surah on the phone, so that its ayahs can be heard without internet. */
@Composable
private fun Audio(reciter: Reciter, title: Title, close: () -> Unit) {
    val listen = reciter.listen
    val numbers = reciter.numbers(title)
    val download = listen.download
    val running = download?.takeUnless { it.failed }
    val here = running == null && listen.hasAll(numbers)
    AlertDialog(
        close,
        confirmButton = {
            when {
                running != null -> TextButton({ listen.cancelDownload() }) { Text(stringResource(R.string.cancel)) }
                here -> TextButton({ listen.delete(numbers) }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
                else -> TextButton({ listen.download(title, numbers) }) { Text(stringResource(R.string.download, title.megabytes)) }
            }
        },
        dismissButton = { TextButton(close) { Text(stringResource(R.string.close)) } },
        title = { Text(stringResource(R.string.husary, (running?.title ?: title).shown())) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (running != null) {
                    Text(stringResource(R.string.downloading, running.done, running.title.ayahs))
                    LinearProgressIndicator({ running.done / running.title.ayahs.toFloat() }, Modifier.fillMaxWidth())
                } else Text(stringResource(if (here) R.string.downloaded else R.string.download_text, title.megabytes))
                if (running == null && download != null && download.title == title) Text(stringResource(R.string.download_failed, download.done, title.ayahs), color = MaterialTheme.colorScheme.error)
            }
        },
    )
}

/** Asks for the first and the last ayah to recite. */
@Composable
private fun Range(take: Take, close: () -> Unit, choose: (IntRange) -> Unit) {
    val count = take.surah.ayahs.size
    var from by rememberSaveable { mutableStateOf("${take.ayahs.first}") }
    var to by rememberSaveable { mutableStateOf("${take.ayahs.last}") }
    val first = from.toIntOrNull() ?: 0
    val last = to.toIntOrNull() ?: 0
    AlertDialog(
        close,
        confirmButton = { TextButton({ choose(first..last) }, enabled = first in 1..last && last <= count) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton({ choose(1..count) }) { Text(stringResource(R.string.whole_surah)) } },
        title = { Text(stringResource(R.string.choose_ayahs)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Number(from, R.string.from_ayah, first !in 1..count, Modifier.weight(1f)) { from = it }
                    Number(to, R.string.to_ayah, last !in maxOf(1, first)..count, Modifier.weight(1f)) { to = it }
                }
                Text(stringResource(R.string.range_hint, count))
            }
        },
    )
}

@Composable
internal fun Number(value: String, label: Int, wrong: Boolean, modifier: Modifier, change: (String) -> Unit) = OutlinedTextField(
    value, { typed -> change(typed.mapNotNull { it.digitToIntOrNull() }.joinToString("").take(3)) }, // Arabic keyboards may type other digits
    modifier, label = { Text(stringResource(label)) }, isError = wrong, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
)

/** "Ayahs 3 to 7", or "Ayah 3". */
@Composable
internal fun ayahs(run: IntRange) = if (run.first == run.last) stringResource(R.string.ayah, run.first) else stringResource(R.string.ayahs, run.first, run.last)

/** Which words can't be seen until they are recited. */
private enum class Hiding { None, Half, All }

/**
 * Some ayahs of the surah: words not recited yet are grey, or not there at all as [hiding] says, recited ones are
 * green, and the ones to check are red. [shown]: the word to keep on the screen. [ask]: a recited word was tapped.
 */
@Composable
private fun Ayahs(ayahs: IntRange, reciter: Reciter, surah: Surah, hiding: Hiding, shown: Int?, listening: Boolean, ask: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val words = surah.first(ayahs.first) until surah.first(ayahs.last) + surah.ayahs[ayahs.last - 1].size
    val part by remember(surah, words) { derivedStateOf(structuralEqualityPolicy()) { reciter.take?.within(words) } } // drawn again only when something changes here
    val take = part ?: return
    fun color(at: Int) = when {
        take.toCheck.any { at in it.words } -> colors.error
        take.judged.any { at in it } -> colors.primary
        hiding == Hiding.All || hiding == Hiding.Half && at % 2 == 1 -> Color.Transparent
        else -> colors.onSurfaceVariant
    }
    val places = HashMap<Int, IntRange>()
    val text = buildAnnotatedString {
        for (ayah in ayahs) {
            surah.ayahs[ayah - 1].forEachIndexed { w, word ->
                val at = surah.first(ayah) + w
                places[at] = length until length + word.length
                if (reciter.done && take.judged.any { at in it }) withLink(LinkAnnotation.Clickable("$at", TextLinkStyles(SpanStyle(color(at)))) { ask(at) }) { append(word) }
                else withStyle(SpanStyle(color(at))) { append(word) }
                append(if (w < surah.ayahs[ayah - 1].lastIndex) " " else "\u00A0") // keeps the ayah's number on the line of its last word
            }
            appendInlineContent("$ayah", "($ayah)")
            append(" ")
        }
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val tapped by rememberUpdatedState { at: Offset ->
        val lines = layout
        val line = lines?.getLineForVerticalPosition(at.y)
        if (line != null && at.x in lines.getLineLeft(line)..lines.getLineRight(line)) {
            val character = lines.getOffsetForPosition(at)
            places.entries.find { character in it.value }?.key?.takeIf { word -> take.judged.any { word in it } }?.let(ask)
        }
    }
    val patches = listOfNotNull(take.at?.takeIf { listening }?.let { it..it to colors.primaryContainer }) +
        take.toCheck.map { it.words to colors.errorContainer } + take.saidRight.map { it.words to colors.primaryContainer }
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(shown, layout != null) { // its line stays on the screen, with the next one under it
        val line = places[shown]?.let { layout?.getBoundingBox(it.first) }
        if (line != null) view.bringIntoView(line.copy(bottom = line.bottom + line.height))
    }
    Text(
        text,
        Modifier.fillMaxWidth().bringIntoViewRequester(view)
            // While reciting, the text changes many times a second, so the words can't be links yet: a tap is looked up here.
            .then(if (reciter.done) Modifier else Modifier.pointerInput(Unit) { detectTapGestures { tapped(it) } })
            .drawBehind { layout?.let { for ((run, color) in patches) patch(it, run.map { w -> places.getValue(w) }, color) } }
            // a screen reader doesn't give the hidden words away either
            .then(if (hiding != Hiding.None) Modifier.clearAndSetSemantics { this.text = AnnotatedString(words.filter { color(it) != Color.Transparent }.joinToString(" ") { surah[it] }) } else Modifier),
        inlineContent = ayahs.associate { "$it" to ayahNumber(it) },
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
private fun Result(take: Take) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider(color = colors.outlineVariant)
        val span = take.span
        Text(
            if (span == null) stringResource(R.string.no_words_heard) else stringResource(R.string.words_heard, take.heard, span.count()),
            color = colors.onBackground, style = MaterialTheme.typography.titleLarge,
        )
        if (span != null) Text(
            stringResource(R.string.of_ayahs, ayahs(take.surah.ayahOf(span.first)..take.surah.ayahOf(span.last)), take.surah.ayahs.size),
            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            stringResource(if (span == null) R.string.try_closer else if (take.toCheck.isEmpty()) R.string.nothing_to_check else R.string.can_be_wrong),
            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun Check(alert: Alert, reciter: Reciter, surah: Surah, correct: () -> Unit, show: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable(onClick = show).padding(vertical = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Column {
            Text(stringResource(alert.label), color = colors.error, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.ayah, surah.ayahOf(alert.words.first)), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            if (alert.heard.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.sounded_like) + " ", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                Arabic(alert.heard, 18, colors.onSurfaceVariant, Modifier)
            }
            TextButton(correct, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(0.dp)) { Text(stringResource(if (alert.kind == "mine") R.string.remove_mark else R.string.said_right)) }
            Hear(reciter, surah.ayahOf(alert.words.first))
        }
        Arabic(alert.words.joinToString(" ") { surah[it] }, 24, colors.error, Modifier.weight(1f).padding(start = 16.dp), farSide())
    }
}

@Composable
private fun Share(reciter: Reciter, take: Take) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (take.at != null) Text(
            stringResource(R.string.slowest, String.format(Locale.ROOT, "%.1f", reciter.slowestMs / 1000f)),
            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
        )
        val context = LocalContext.current
        OutlinedButton({ context.share(reciter.recording, take) }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(16.dp)) {
            Text(stringResource(R.string.share), color = colors.onBackground)
        }
        Text(stringResource(R.string.share_note), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        if (reciter.improve.open && take.span != null) SendToImprove(reciter.improve, reciter.recording, take.report(context.version()))
        if (reciter.byHeart && take.perfect && take.ayahs == 1..take.surah.ayahs.size) Button({ context.shareCard(take.surah.title) }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(16.dp)) {
            Text(stringResource(R.string.share_card))
        }
    }
}

private fun Context.version() = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()

private fun Context.share(recording: File, take: Take) {
    val note = File(recording.parentFile, "${recording.nameWithoutExtension}.txt")
    note.writeText(take.report(version()))
    startActivity(
        Intent.createChooser(
            Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(listOf(recording, note).map { FileProvider.getUriForFile(this, "$packageName.shared", it) })),
            null,
        ),
    )
}

/** Where a row ends, on the left when the phone is in Arabic. */
@Composable
internal fun farSide() = if (LocalLayoutDirection.current == LayoutDirection.Rtl) TextAlign.Left else TextAlign.Right

@Composable
internal fun Arabic(text: String, size: Int, color: Color, modifier: Modifier, align: TextAlign = TextAlign.Center) = Text(
    text, modifier, color = color,
    style = TextStyle(fontFamily = Quran, fontSize = size.sp, lineHeight = (size * 2).sp, textAlign = align, textDirection = TextDirection.Rtl),
)

@Composable
private fun Credits() {
    val link = TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline))
    val privacy = stringResource(R.string.privacy)
    val sources = listOf(
        Triple(stringResource(R.string.quran_text), "Tanzil Project", "https://tanzil.net"),
        Triple(stringResource(R.string.engine), "Tilawa", "https://tilawa.dev"),
        Triple(stringResource(R.string.audio), "Islamic Network", "https://alquran.cloud"),
    )
    Text(
        stringResource(R.string.credits_reading).let { reading ->
            buildAnnotatedString {
                append("$reading ")
                withLink(LinkAnnotation.Url(PRIVACY, link)) { append(privacy) }
                for ((what, name, page) in sources) {
                    append(". $what: ")
                    withLink(LinkAnnotation.Url(page, link)) { append(name) }
                }
                append(".")
            }
        },
        Modifier.fillMaxWidth().padding(top = 8.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
    )
}

private val Alert.label
    get() = when (kind) {
        "left_out" -> if (words.first == words.last) R.string.left_out else R.string.skipped
        "word" -> R.string.different_word
        "mine" -> R.string.marked_by_you
        else -> R.string.vowel
    }
