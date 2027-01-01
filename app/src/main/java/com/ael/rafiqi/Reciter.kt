package com.ael.rafiqi

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import android.system.Os
import android.util.AtomicFile
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.tilawa.Passage
import dev.tilawa.Tilawa
import dev.tilawa.TilawaEvent
import dev.tilawa.TilawaException
import dev.tilawa.TilawaOptions
import dev.tilawa.TilawaSession
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Listens to one recitation at a time and keeps what the screen shows of it. */
class Reciter(app: Application) : AndroidViewModel(app) {
    enum class State { Loading, Ready, Opening, Listening, Finishing, Failed }

    var state by mutableStateOf(State.Loading)
        private set
    var problem by mutableStateOf<String?>(null)
        private set
    /** The 114 surahs to choose from. */
    var titles by mutableStateOf(emptyList<Title>())
        private set
    /** The surah on the screen and what was heard of it. */
    var take by mutableStateOf<Take?>(null)
        private set
    /** True once a recitation has ended: its result stays up until the next one. */
    var done by mutableStateOf(false)
        private set
    /** The recitations so far, the latest first. */
    var history by mutableStateOf(emptyList<Past>())
        private set
    /** The longest time between a word being said and the screen showing it, to see whether this phone keeps up. */
    var slowestMs by mutableStateOf(0L)
        private set

    private val settings = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private var hidden by mutableStateOf(settings.getBoolean("hide", false))
    /** Whether a word only shows once it was recited. */
    var hide
        get() = hidden
        set(on) {
            hidden = on
            settings.edit().putBoolean("hide", on).apply()
            if (!on && !done && !learning) byHeart = false // the words were in sight for a part of this recitation
        }
    /** Whether the words were hidden during the last recitation. */
    var byHeart by mutableStateOf(false)
        private set

    /** What is held by heart, from the history. */
    val memory by derivedStateOf { history.memory() }

    /** The ayahs being learned. The lesson waits here while something else is recited. */
    var lesson by mutableStateOf(settings.getString("lesson", null)?.let(::readLesson))
        private set
    /** Whether the lesson is what is on the screen. */
    var learning by mutableStateOf(false)
        private set
    /** True when a lesson just ended: all its ayahs are on the screen, to be recited together. */
    var learned by mutableStateOf(false)
        private set
    private var kept = false // whether the last recitation is in the history

    private var ayahsADay by mutableStateOf(settings.getInt("goal", 5))
    var goal
        get() = ayahsADay
        set(ayahs) { ayahsADay = ayahs; settings.edit().putInt("goal", ayahs).apply() }

    /** The guide to show: for a new user, for an update that brought much, or none. */
    var guide by mutableStateOf(
        app.packageManager.getPackageInfo(app.packageName, 0).run { if (settings.getInt("guide", 0) >= GUIDE) null else if (firstInstallTime == lastUpdateTime) Guide.Welcome else Guide.New },
    )

    fun guided() {
        guide = null
        settings.edit().putInt("guide", GUIDE).apply()
    }

    private var online by mutableStateOf(settings.getBoolean("online", false))
    /** Whether the user was told that hearing an ayah uses the internet, and agreed. */
    var internet
        get() = online
        set(yes) { online = yes; settings.edit().putBoolean("online", yes).apply() }
    val listen = Listen(viewModelScope, File(app.cacheDir, "ayahs"), File(app.filesDir, "ayahs"))

    val improve = Improve(viewModelScope, settings, app.getString(R.string.voices))

    private val historyFile = historyFile(app)
    private val oneByOne = Dispatchers.IO.limitedParallelism(1) // so that an older history is never written over a newer one

    private var tilawa: Tilawa? = null
    private var startedAt = 0L

    /** Completed to end the recitation in progress, even while its microphone is still opening. */
    private var ending = CompletableDeferred<Unit>()

    /** See [Take.correct]. */
    fun correct(at: Int) {
        take = take?.correct(at)
        if (!done || !kept) return // the history gets it at the end, or not at all
        history.firstOrNull()?.let { last -> take?.past(last.time, byHeart)?.let { keepHistory(listOf(it) + history.drop(1)) } } // the latest one is this one
    }

    /** The last recitation as a 16 kHz mono WAV file, to share it. */
    var recording = File("")
        private set

    init { load() }

    fun load() {
        state = State.Loading
        problem = null
        viewModelScope.launch {
            try {
                Os.setenv("ORT_DISABLE_TELEMETRY", "1", true) // ONNX Runtime, which runs the model, reports its use to Microsoft otherwise
                titles = withContext(Dispatchers.IO) {
                    unpackEngine(getApplication())
                    readTitles(getApplication<Application>().assets.open("surahs.tsv").reader().use { it.readText() })
                }
                history = withContext(oneByOne) { historyFile.read() }
                show(titles[settings.getInt("surah", 93) - 1], settings.getInt("from", 1)..settings.getInt("to", Int.MAX_VALUE))
                // The word verifier belongs to the engine's own checks, which Rafiqi's take the place of (tilawa-embedded.js).
                tilawa = Tilawa.create(getApplication(), TilawaOptions(tier = "full", telemetry = false, extra = mapOf("wordVerifier" to false)))
                state = State.Ready
            } catch (e: TilawaException) {
                fail(e)
            } catch (e: IOException) {
                fail(e)
            }
        }
    }

    /** Opens a surah, or some [ayahs] of it. */
    fun open(title: Title, ayahs: IntRange = 1..title.ayahs) {
        if (state != State.Ready) return
        settings.edit().putInt("surah", title.number).putInt("from", ayahs.first).putInt("to", ayahs.last).apply()
        listen.stop()
        learning = false
        learned = false
        viewModelScope.launch { show(title, ayahs) }
    }

    /** Opens some ayahs to recite them by heart. */
    fun review(title: Title, ayahs: IntRange = 1..title.ayahs) {
        hide = true
        open(title, ayahs)
    }

    /** Opens a step of a lesson. */
    fun learn(next: Lesson) {
        if (state != State.Ready) return
        listen.stop()
        lesson = next
        settings.edit().putString("lesson", next.toString()).apply()
        learning = true
        learned = false
        val title = titles[next.surah - 1]
        viewModelScope.launch { show(title, next.passage(title)) }
    }

    /** Goes on to the next step of the lesson, or ends it. */
    fun goOn() {
        val now = lesson ?: return
        val title = titles[now.surah - 1]
        now.next(title)?.let { return learn(it) }
        lesson = null
        settings.edit().remove("lesson").apply()
        review(title, now.from..now.to)
        learned = true
    }

    private suspend fun show(title: Title, ayahs: IntRange) {
        val surah = take?.surah?.takeIf { it.title == title }
        take = null
        done = false
        take = Take(
            surah ?: withContext(Dispatchers.IO) { readSurah(File(folder(getApplication()), "reference/ref-v3.json"), title) },
            ayahs.first.coerceIn(1, title.ayahs)..ayahs.last.coerceIn(1, title.ayahs),
        )
    }

    /** The number of an ayah of the open surah, counted from 1 through the whole Quran. */
    fun number(ayah: Int) = numbers(take!!.surah.title).first + ayah - 1

    /** The numbers of all the ayahs of a surah. */
    fun numbers(title: Title) = titles.take(title.number - 1).sumOf { it.ayahs }.let { before -> before + 1..before + title.ayahs }

    fun clearHistory() = keepHistory(emptyList())

    private fun keepHistory(all: List<Past>) {
        history = all.take(5000) // shortcut: what was last recited before these is forgotten, give the memory its own file if anyone gets there
        val text = history.joinToString("\n") { it.json() }
        viewModelScope.launch(oneByOne) {
            val file = historyFile.startWrite()
            try {
                file.write(text.toByteArray())
                historyFile.finishWrite(file)
            } catch (_: IOException) {
                historyFile.failWrite(file) // no room left: the older history stays
            }
        }
    }

    private fun fail(e: Exception) {
        problem = getApplication<Application>().inLanguage().getString(R.string.not_ready, e.message)
        state = State.Failed
    }

    /** Listens to the microphone until [stop], or to a [clip] when tools/try_app.py tries the app on an emulator. */
    fun start(clip: File? = null) {
        val engine = tilawa
        val chosen = take
        if (state != State.Ready || engine == null || chosen == null) return
        val surah = chosen.surah
        val time = System.currentTimeMillis()
        listen.stop()
        state = State.Opening
        problem = null
        take = Take(surah, chosen.ayahs)
        done = false
        slowestMs = 0
        learned = false
        byHeart = if (learning) lesson!!.step >= Step.Heart else hide
        kept = !learning || byHeart // reading a new ayah for the first time is no mistake to remember
        ending = CompletableDeferred()
        viewModelScope.launch {
            var session: TilawaSession? = null
            try {
                session = engine.startMemorization(Passage(surah.title.number, chosen.ayahs.first, chosen.ayahs.last))
                val following = launch(start = CoroutineStart.UNDISPATCHED) { follow(session) }
                keep(surah.title) { sound -> if (clip == null) record(session, sound) else play(session, sound, clip) }
                state = State.Finishing
                session.end() // lets the last words through and judges them
                following.join()
            } catch (e: TilawaException) {
                problem = problem ?: e.message
            } catch (e: IOException) {
                problem = e.message
            } finally {
                session?.dispose()
            }
            done = problem == null || take?.heard != 0
            if (kept) take?.past(time, byHeart)?.let { keepHistory(listOf(it) + history) }
            state = State.Ready
        }
    }

    fun stop() {
        ending.complete(Unit)
    }

    private suspend fun follow(session: TilawaSession) = try {
        session.events.collect { e ->
            take = take?.plus(e)
            if (e is TilawaEvent.Position && e.state == "locked" && state == State.Listening) slowestMs = maxOf(slowestMs, SystemClock.elapsedRealtime() - startedAt - e.timeMs)
            // A lesson has many short recitations, so each ends by itself. The last word is judged once it is over.
            if (learning && state == State.Listening && take?.run { judged.lastOrNull()?.last == surah.last(ayahs.last) } == true) stop()
        }
    } catch (e: TilawaException) {
        problem = e.message
        stop()
    }

    private fun begin() {
        startedAt = SystemClock.elapsedRealtime()
        state = State.Listening
    }

    @SuppressLint("MissingPermission") // the screen asks for it before it calls start()
    private suspend fun record(session: TilawaSession, sound: RandomAccessFile) {
        val format = AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_IN_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
        // VOICE_RECOGNITION: the sound as it is, without noise suppression. The buffer holds 10 s for a phone that falls behind.
        val microphone = try {
            AudioRecord.Builder().setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION).setAudioFormat(format).setBufferSizeInBytes(20 * RATE).build()
        } catch (_: UnsupportedOperationException) { throw IOException(getApplication<Application>().inLanguage().getString(R.string.microphone_busy)) }
        try {
            microphone.startRecording()
            if (microphone.recordingState != AudioRecord.RECORDSTATE_RECORDING) throw IOException(getApplication<Application>().inLanguage().getString(R.string.microphone_busy))
            begin()
            val samples = ShortArray(10 * RATE)
            do {
                val last = ending.isCompleted
                val count = withContext(Dispatchers.IO) {
                    val n = microphone.read(samples, 0, RATE / 10) // waits for 100 ms of sound...
                    if (n <= 0) n else n + maxOf(0, microphone.read(samples, n, samples.size - n, AudioRecord.READ_NON_BLOCKING)) // ...then takes all there is
                }
                if (count <= 0) throw IOException(getApplication<Application>().inLanguage().getString(R.string.microphone_busy))
                hear(session, sound, samples.copyOf(count))
            } while (!last)
        } finally {
            microphone.release()
        }
    }

    /** A 16 kHz mono WAV, as fast as it was spoken. */
    private suspend fun play(session: TilawaSession, sound: RandomAccessFile, wav: File) {
        val bytes = ByteBuffer.wrap(wav.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        bytes.position(HEADER)
        val pcm = bytes.asShortBuffer()
        begin()
        while (pcm.hasRemaining() && !ending.isCompleted) {
            val due = minOf(((SystemClock.elapsedRealtime() - startedAt) * RATE / 1000).toInt() - pcm.position(), pcm.remaining())
            if (due < RATE / 10 && due < pcm.remaining()) delay(20) else hear(session, sound, ShortArray(due).also { pcm.get(it) })
        }
    }

    private suspend fun hear(session: TilawaSession, sound: RandomAccessFile, samples: ShortArray) {
        val bytes = ByteBuffer.allocate(2 * samples.size).order(ByteOrder.LITTLE_ENDIAN)
        bytes.asShortBuffer().put(samples)
        withContext(Dispatchers.IO) { sound.write(bytes.array()) }
        session.pushAudio(FloatArray(samples.size) { samples[it] / 32768f })
    }

    /** Writes what [listen] hears to a new [recording]. */
    private suspend fun keep(title: Title, listen: suspend (RandomAccessFile) -> Unit) {
        val folder = File(getApplication<Application>().cacheDir, "shared")
        recording = File(folder, "Rafiqi ${title.number} ${title.name.replace("'", "")}.wav")
        val sound = withContext(Dispatchers.IO) {
            folder.deleteRecursively()
            folder.mkdirs()
            RandomAccessFile(recording, "rw").apply { write(ByteArray(HEADER)) }
        }
        try {
            listen(sound)
        } finally {
            withContext(Dispatchers.IO + NonCancellable) {
                val size = sound.length().toInt()
                val header = ByteBuffer.allocate(HEADER).order(ByteOrder.LITTLE_ENDIAN)
                header.put("RIFF".toByteArray()).putInt(size - 8).put("WAVEfmt ".toByteArray())
                    .putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(2 * RATE).putShort(2).putShort(16).put("data".toByteArray()).putInt(size - HEADER)
                sound.seek(0)
                sound.write(header.array())
                sound.close()
            }
        }
    }

    override fun onCleared() {
        listen.stop()
        // viewModelScope is cancelled by now
        tilawa?.let { CoroutineScope(Dispatchers.Default).launch { it.dispose() } }
    }

    private companion object {
        const val RATE = 16_000
        const val HEADER = 44
        const val GUIDE = 1 // one more when an update brings enough to be shown around again
    }
}

/** Empty before the first recitation. */
internal fun AtomicFile.read() = if (baseFile.exists()) readHistory(readFully().decodeToString()) else emptyList()

internal fun historyFile(context: Context) = AtomicFile(File(context.filesDir, "history.jsonl"))

/**
 * The engine downloads its model on first use. It ships inside the app instead, copied to where the engine looks first, so
 * the app never needs the internet. Copied again after each update of the app.
 */
private fun unpackEngine(app: Application) {
    val folder = folder(app)
    val version = app.packageManager.getPackageInfo(app.packageName, 0).lastUpdateTime.toString()
    val stamp = File(folder, "unpacked")
    if (stamp.exists() && stamp.readText() == version) return
    folder.deleteRecursively() // the files of an older version
    for ((asset, name) in ENGINE_FILES) {
        val file = File(folder, name)
        file.parentFile!!.mkdirs()
        app.assets.open("engine/$asset").use { from -> file.outputStream().use { from.copyTo(it) } }
    }
    stamp.writeText(version)
}

private fun folder(app: Application) = File(app.noBackupFilesDir, "tilawa")

private val ENGINE_FILES = mapOf(
    "model.onnx" to "tilawa-v3-full-c16-l256-int8@1/model.onnx",
    "reference.json" to "reference/ref-v3.json",
    "ear.onnx" to "rafiqi-ear/ear.onnx", // Rafiqi's own: listens to each word again (EAR in tilawa-embedded.js)
)
