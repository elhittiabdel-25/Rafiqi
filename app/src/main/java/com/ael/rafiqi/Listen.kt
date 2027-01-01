package com.ael.rafiqi

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A surah being downloaded: [done] of its ayahs are on the phone. */
data class Download(val title: Title, val done: Int, val failed: Boolean = false)

/**
 * Plays one ayah at a time, read by Mahmoud Khalil Al-Husary (Hafs), from the Islamic Network's free audio service. This and
 * Improve.kt are all that uses the internet in the app. An ayah that was heard stays in [cache], which the phone may empty, as the service
 * asks. The surahs the user downloads stay in [kept].
 */
class Listen(private val scope: CoroutineScope, private val cache: File, private val kept: File) {
    enum class State { Loading, Playing, Failed }

    /** The ayah last asked for, counted from 1 through the whole Quran, and what became of it. */
    var ayah by mutableStateOf<Int?>(null)
        private set
    var state by mutableStateOf(State.Loading)
        private set

    /** The download that is running, or that stopped halfway. */
    var download by mutableStateOf<Download?>(null)
        private set
    private var changes by mutableIntStateOf(0) // what is on the phone changed

    private var downloading: Job? = null
    private var job: Job? = null
    private var player: MediaPlayer? = null

    fun play(number: Int) {
        stop()
        ayah = number
        state = State.Loading
        job = scope.launch {
            try {
                val file = withContext(Dispatchers.IO) { find(number) ?: fetch(number, cache) }
                player = MediaPlayer().apply {
                    setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    setOnCompletionListener { this@Listen.stop() } // not only the player's own stop()
                    setDataSource(file.path)
                    prepare() // a small file on the phone
                    start()
                    playbackParams = PlaybackParams().setPitch(1f).setSpeed(1.25f) // the pace of the same recitation in Re-Iman, chosen by ear
                }
                state = State.Playing
                changes++
            } catch (_: IOException) {
                state = State.Failed
            }
        }
    }

    fun stop() {
        job?.cancel()
        player?.release()
        player = null
        ayah = null
    }

    private fun find(number: Int) = listOf(kept, cache).map { File(it, "$number.mp3") }.find { it.exists() }

    /** Whether an ayah can be heard without internet. */
    fun has(number: Int) = changes >= 0 && find(number) != null

    /** Whether a whole surah was downloaded; [ayahs] are its numbers in the whole Quran. */
    fun hasAll(ayahs: IntRange) = changes >= 0 && ayahs.all { File(kept, "$it.mp3").exists() }

    /**
     * Keeps a surah on the phone. What is there already is not fetched again, so a download that stopped goes on from there.
     * shortcut: it runs only while the app does, use WorkManager if long surahs often stop halfway.
     */
    fun download(title: Title, ayahs: IntRange) {
        downloading?.cancel()
        download = Download(title, 0)
        downloading = scope.launch {
            try {
                for (number in ayahs) {
                    withContext(Dispatchers.IO) { keep(number) }
                    download = Download(title, number - ayahs.first + 1)
                }
                download = null
            } catch (_: IOException) {
                download = download?.copy(failed = true)
            }
            changes++
        }
    }

    fun cancelDownload() {
        downloading?.cancel()
        download = null
        changes++
    }

    fun delete(ayahs: IntRange) {
        stop()
        for (folder in listOf(kept, cache)) for (number in ayahs) File(folder, "$number.mp3").delete()
        changes++
    }

    private suspend fun keep(number: Int) {
        val file = File(kept, "$number.mp3")
        if (file.exists()) return
        kept.mkdirs()
        if (File(cache, file.name).renameTo(file)) return
        for (pause in listOf(1_000L, 4_000L)) try {
            fetch(number, kept)
            return
        } catch (_: IOException) {
            delay(pause) // the service slows down those who ask too fast
        }
        fetch(number, kept)
    }

    private fun fetch(number: Int, folder: File): File {
        val file = File(folder, "$number.mp3")
        folder.mkdirs()
        val part = File.createTempFile("$number", null, folder)
        val connection = URL("https://cdn.islamic.network/quran/audio/128/ar.husary/$number.mp3").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
            connection.inputStream.use { from -> part.outputStream().use { from.copyTo(it) } }
            if (!part.renameTo(file)) throw IOException("Could not keep ayah $number")
        } finally {
            connection.disconnect()
            part.delete()
        }
        return file
    }
}
