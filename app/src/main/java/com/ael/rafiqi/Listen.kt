package com.ael.rafiqi

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Plays one ayah at a time, read by Mahmoud Khalil Al-Husary (Hafs), from the Islamic Network's free audio service. This is the
 * only thing in the app that uses the internet. What was fetched stays in [folder], the phone's cache, as the service asks.
 */
class Listen(private val scope: CoroutineScope, private val folder: File) {
    enum class State { Loading, Playing, Failed }

    /** The ayah last asked for, counted from 1 through the whole Quran, and what became of it. */
    var ayah by mutableStateOf<Int?>(null)
        private set
    var state by mutableStateOf(State.Loading)
        private set

    private var job: Job? = null
    private var player: MediaPlayer? = null

    fun play(number: Int) {
        stop()
        ayah = number
        state = State.Loading
        job = scope.launch {
            try {
                val file = withContext(Dispatchers.IO) { fetch(number) }
                player = MediaPlayer().apply {
                    setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    setOnCompletionListener { stop() }
                    setDataSource(file.path)
                    prepare() // a small file on the phone
                    start()
                    playbackParams = PlaybackParams().setPitch(1f).setSpeed(1.25f) // the pace of the same recitation in Re-Iman, chosen by ear
                }
                state = State.Playing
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

    private fun fetch(number: Int): File {
        val file = File(folder, "$number.mp3")
        if (file.exists()) return file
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
