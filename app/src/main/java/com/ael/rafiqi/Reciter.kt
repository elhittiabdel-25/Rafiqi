package com.ael.rafiqi

import android.app.Application
import android.os.SystemClock
import android.system.Os
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.tilawa.Passage
import dev.tilawa.SessionPolicy
import dev.tilawa.Tilawa
import dev.tilawa.TilawaEvent
import dev.tilawa.TilawaException
import dev.tilawa.TilawaOptions
import dev.tilawa.TilawaSession
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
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
    var take by mutableStateOf(Take())
        private set
    /** True once a recitation has ended: its result stays up until the next one. */
    var done by mutableStateOf(false)
        private set
    /** The longest time between a word being said and the screen showing it, to see whether this phone keeps up. */
    var slowestMs by mutableStateOf(0L)
        private set

    private var tilawa: Tilawa? = null
    private var startedAt = 0L

    /** Completed to end the recitation in progress, even while its microphone is still opening. */
    private var ending = CompletableDeferred<Unit>()

    init { load() }

    fun load() {
        state = State.Loading
        problem = null
        viewModelScope.launch {
            try {
                Os.setenv("ORT_DISABLE_TELEMETRY", "1", true) // ONNX Runtime, which runs the model, reports its use to Microsoft otherwise
                withContext(Dispatchers.IO) { unpackEngine(getApplication()) }
                tilawa = Tilawa.create(getApplication(), TilawaOptions(telemetry = false))
                state = State.Ready
            } catch (e: TilawaException) {
                fail(e)
            } catch (e: IOException) {
                fail(e)
            }
        }
    }

    private fun fail(e: Exception) {
        problem = "Rafiqi could not get ready to listen. (${e.message})"
        state = State.Failed
    }

    /** Listens to the microphone until [stop], or to a [clip] when tools/try_app.py tries the app on an emulator. */
    fun start(clip: File? = null) {
        val engine = tilawa
        if (state != State.Ready || engine == null) return
        state = State.Opening
        problem = null
        take = Take()
        done = false
        slowestMs = 0
        ending = CompletableDeferred()
        viewModelScope.launch {
            var session: TilawaSession? = null
            try {
                session = engine.startMemorization(Passage(SURAH, 1, AYAHS.size), POLICY)
                val following = launch(start = CoroutineStart.UNDISPATCHED) { follow(session) }
                val microphone = if (clip == null) session.listen() else null
                startedAt = SystemClock.elapsedRealtime()
                state = State.Listening
                if (clip == null) ending.await() else session.play(clip)
                state = State.Finishing
                microphone?.stop() ?: session.end() // lets the last words through and settles the open alerts
                following.join()
            } catch (e: TilawaException) {
                problem = problem ?: if (e.name == "MicrophoneError") "The microphone is not available. Another app may be using it." else e.message
            } finally {
                session?.dispose() // closes the microphone too
            }
            done = problem == null || take.heard.isNotEmpty()
            state = State.Ready
        }
    }

    fun stop() {
        ending.complete(Unit)
    }

    private suspend fun follow(session: TilawaSession) = try {
        session.events.collect { e ->
            take += e
            if (e is TilawaEvent.Position) slowestMs = maxOf(slowestMs, SystemClock.elapsedRealtime() - startedAt - e.timeMs)
        }
    } catch (e: TilawaException) {
        problem = e.message
        stop()
    }

    override fun onCleared() {
        // viewModelScope is cancelled by now
        tilawa?.let { CoroutineScope(Dispatchers.Default).launch { it.dispose() } }
    }

    private companion object {
        /**
         * Skipped, swapped and added words are always checked. These are the sounds checked with them. Left out on purpose:
         * "madd_natural" and "consonant_other", which raised most of the false alarms on good reciters (README, "How well it
         * hears"), and the tajweed classes, not tested yet.
         */
        val SOUNDS = listOf("short_vowel", "long_vowel", "vowel_length", "missing_shadda") +
            listOf("h_ha", "ain_hamza", "sad_sin", "dad_dal", "ta_ta", "qaf_kaf", "dhal_zay", "tha_sin", "zha_dhal", "kha_ha", "shin_sin").map { "consonant_$it" }

        val POLICY = SessionPolicy(SessionPolicy.Confirm.AfterNextWord, pronunciation = SessionPolicy.Pronunciation.Only(SOUNDS))
    }
}

/**
 * The engine downloads its model on first use. It ships inside the app instead, copied to where the engine looks first, so
 * the app never needs the internet. Copied again after each update of the app.
 */
private fun unpackEngine(app: Application) {
    val folder = File(app.noBackupFilesDir, "tilawa")
    val version = app.packageManager.getPackageInfo(app.packageName, 0).lastUpdateTime.toString()
    val stamp = File(folder, "unpacked")
    if (stamp.exists() && stamp.readText() == version) return
    for ((asset, name) in ENGINE_FILES) {
        val file = File(folder, name)
        file.parentFile!!.mkdirs()
        app.assets.open("engine/$asset").use { from -> file.outputStream().use { from.copyTo(it) } }
    }
    stamp.writeText(version)
}

private val ENGINE_FILES = mapOf(
    "stream.onnx" to "tilawa-v6-lite-int8@2/model.onnx",
    "verifier.onnx" to "tilawa-v6-verifier-int8@2/verifier.onnx",
    "reference.json" to "reference/ref-v6-45.json",
)

/** A 16 kHz mono WAV, pushed as fast as it would be spoken. */
private suspend fun TilawaSession.play(wav: File) = withContext(Dispatchers.Default) {
    val bytes = ByteBuffer.wrap(wav.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
    bytes.position(44) // past the header
    val pcm = bytes.asShortBuffer()
    var due = SystemClock.elapsedRealtime()
    while (pcm.hasRemaining() && !isEnded) {
        pushAudio(FloatArray(minOf(1_600, pcm.remaining())) { pcm.get() / 32768f })
        due += 100
        delay(due - SystemClock.elapsedRealtime())
    }
}
