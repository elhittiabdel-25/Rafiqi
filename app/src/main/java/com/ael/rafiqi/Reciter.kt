package com.ael.rafiqi

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import android.system.Os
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
    /** The longest time between a word being said and the screen showing it, to see whether this phone keeps up. */
    var slowestMs by mutableStateOf(0L)
        private set

    private val settings = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private var hidden by mutableStateOf(settings.getBoolean("hide", false))
    /** Whether a word only shows once it was recited. */
    var hide
        get() = hidden
        set(on) { hidden = on; settings.edit().putBoolean("hide", on).apply() }

    private var tilawa: Tilawa? = null
    private var startedAt = 0L

    /** Completed to end the recitation in progress, even while its microphone is still opening. */
    private var ending = CompletableDeferred<Unit>()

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
                show(titles[settings.getInt("surah", 93) - 1])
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

    /** Opens another surah. */
    fun open(title: Title) {
        if (state != State.Ready) return
        settings.edit().putInt("surah", title.number).apply()
        viewModelScope.launch { show(title) }
    }

    private suspend fun show(title: Title) {
        take = null
        done = false
        take = Take(withContext(Dispatchers.IO) { readSurah(File(folder(getApplication()), "reference/ref-v3.json"), title) })
    }

    private fun fail(e: Exception) {
        problem = "Rafiqi could not get ready to listen. (${e.message})"
        state = State.Failed
    }

    /** Listens to the microphone until [stop], or to a [clip] when tools/try_app.py tries the app on an emulator. */
    fun start(clip: File? = null) {
        val engine = tilawa
        val surah = take?.surah
        if (state != State.Ready || engine == null || surah == null) return
        state = State.Opening
        problem = null
        take = Take(surah)
        done = false
        slowestMs = 0
        ending = CompletableDeferred()
        viewModelScope.launch {
            var session: TilawaSession? = null
            try {
                session = engine.startMemorization(Passage(surah.title.number, 1, surah.ayahs.size))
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
            state = State.Ready
        }
    }

    fun stop() {
        ending.complete(Unit)
    }

    private suspend fun follow(session: TilawaSession) = try {
        session.events.collect { e ->
            take = take?.plus(e)
            if (e is TilawaEvent.Other && e.type == "check") android.util.Log.i("com.ael.rafiqi", e.json.takeLast(3500))
            if (e is TilawaEvent.Position && e.state == "locked" && state == State.Listening) slowestMs = maxOf(slowestMs, SystemClock.elapsedRealtime() - startedAt - e.timeMs)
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
        } catch (_: UnsupportedOperationException) { throw IOException(BUSY) }
        try {
            microphone.startRecording()
            if (microphone.recordingState != AudioRecord.RECORDSTATE_RECORDING) throw IOException(BUSY)
            begin()
            val samples = ShortArray(10 * RATE)
            do {
                val last = ending.isCompleted
                val count = withContext(Dispatchers.IO) {
                    val n = microphone.read(samples, 0, RATE / 10) // waits for 100 ms of sound...
                    if (n <= 0) n else n + maxOf(0, microphone.read(samples, n, samples.size - n, AudioRecord.READ_NON_BLOCKING)) // ...then takes all there is
                }
                if (count <= 0) throw IOException(BUSY)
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
        // viewModelScope is cancelled by now
        tilawa?.let { CoroutineScope(Dispatchers.Default).launch { it.dispose() } }
    }

    private companion object {
        const val RATE = 16_000
        const val HEADER = 44
        const val BUSY = "The microphone is not available. Another app may be using it."
    }
}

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
