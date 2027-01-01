package com.ael.rafiqi

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val AGREED = "January 2027" // a new date when improve_text changes what the user agrees to
internal const val PRIVACY = "https://github.com/elhittiabdel-25/Rafiqi/blob/main/PRIVACY.md"

/**
 * Sends a recitation to train and test Rafiqi's listening, when the user taps the button for it and never by itself. It goes to
 * [server] (voices/worker.js) under a random code, made when the user agrees: the only thing that ties the recordings together,
 * and what deletes them.
 */
class Improve(private val scope: CoroutineScope, private val settings: SharedPreferences, private val server: String) {
    enum class State { Idle, Busy, Failed, Refused }

    /** False until there is a place to send to. */
    val open = server.isNotEmpty()
    var code by mutableStateOf(settings.getString("voice", null))
        private set
    var state by mutableStateOf(State.Idle)
        private set

    /** What was sent last. A new recitation or another correction makes it different, and it can be sent again. */
    private var sent by mutableStateOf("")

    fun agree() {
        if (code == null) keep(ByteArray(16).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) })
    }

    fun has(recording: File, note: String) = sent == key(recording, note)

    fun send(recording: File, note: String) = ask {
        val name = "$server/$code/${recording.lastModified()}"
        FileInputStream(recording).use { sound -> // opened first: the next recitation deletes the file, not what is being read
            val size = sound.channel.size()
            val sending = key(recording, note)
            val text = "$note\nAgreed to the text of $AGREED, 18 or older.\n".toByteArray()
            (request("PUT", "$name.txt", text.inputStream(), text.size.toLong()) == 201 && request("PUT", "$name.wav", sound, size) == 201).also { if (it) sent = sending }
        }
    }

    /** Deletes everything that was sent from this phone, and the agreement with it. */
    fun forget() = ask {
        var status: Int
        do status = request("DELETE", "$server/$code") while (status == 202) // it deletes a part at a time
        (status == 204).also { if (it) { keep(null); sent = "" } }
    }

    fun calm() { if (state != State.Busy) state = State.Idle }

    private fun key(recording: File, note: String) = "${recording.lastModified()}\n$note"

    private fun keep(new: String?) {
        code = new
        settings.edit().putString("voice", new).apply()
    }

    private fun ask(request: () -> Boolean) {
        if (state == State.Busy) return
        state = State.Busy
        scope.launch {
            state = try {
                if (withContext(Dispatchers.IO) { request() }) State.Idle else State.Refused
            } catch (_: IOException) {
                State.Failed
            }
        }
    }

    /** The server's answer: an HTTP status. */
    private fun request(method: String, url: String, body: InputStream? = null, size: Long = 0): Int {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 15_000
            connection.readTimeout = 60_000
            if (body != null) {
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(size)
                connection.outputStream.use { body.copyTo(it) }
            }
            return connection.responseCode
        } finally {
            connection.disconnect()
        }
    }
}

/** The button under a result. The first time, it says what happens to the recording and asks. */
@Composable
internal fun SendToImprove(improve: Improve, recording: File, note: String) {
    val colors = MaterialTheme.colorScheme
    var asking by rememberSaveable { mutableStateOf(false) }
    if (improve.has(recording, note)) Text(
        stringResource(R.string.improve_sent), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, colors.primary, style = MaterialTheme.typography.bodyLarge,
    ) else {
        OutlinedButton(
            { if (improve.code == null) asking = true else improve.send(recording, note) },
            Modifier.fillMaxWidth().heightIn(min = 48.dp), improve.state != Improve.State.Busy, RoundedCornerShape(16.dp),
        ) { Text(stringResource(if (improve.state == Improve.State.Busy) R.string.improve_sending else R.string.improve), color = colors.onBackground) }
        Problem(improve)
        Text(stringResource(R.string.improve_note), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    if (asking) {
        var adult by rememberSaveable { mutableStateOf(false) }
        AlertDialog(
            { asking = false },
            confirmButton = { TextButton({ asking = false; improve.agree(); improve.send(recording, note) }, enabled = adult) { Text(stringResource(R.string.improve_agree)) } },
            dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.not_now)) } },
            title = { Text(stringResource(R.string.improve)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.improve_text))
                    val privacy = stringResource(R.string.privacy)
                    Text(buildAnnotatedString { withLink(LinkAnnotation.Url(PRIVACY, TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline)))) { append(privacy) } })
                    Row(Modifier.fillMaxWidth().toggleable(adult, role = Role.Checkbox) { adult = it }.heightIn(min = 48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Checkbox(adult, null)
                        Text(stringResource(R.string.improve_adult))
                    }
                }
            },
        )
    }
}

@Composable
private fun Problem(improve: Improve) {
    if (improve.state == Improve.State.Failed || improve.state == Improve.State.Refused) Text(
        stringResource(if (improve.state == Improve.State.Failed) R.string.improve_failed else R.string.improve_refused),
        Modifier.semantics { liveRegion = LiveRegionMode.Polite }, MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
    )
}

/** What was sent from this phone: its code, and the button that deletes it all. */
@Composable
internal fun SentRecitations(improve: Improve, close: () -> Unit) {
    AlertDialog(
        { improve.calm(); close() },
        confirmButton = { TextButton({ improve.calm(); close() }) { Text(stringResource(R.string.close)) } },
        dismissButton = { if (improve.code != null) TextButton({ improve.forget() }, enabled = improve.state != Improve.State.Busy) { Text(stringResource(R.string.sent_delete), color = MaterialTheme.colorScheme.error) } },
        title = { Text(stringResource(R.string.sent_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (improve.code == null) Text(stringResource(R.string.sent_deleted), Modifier.semantics { liveRegion = LiveRegionMode.Polite }) else {
                    Text(stringResource(R.string.sent_text))
                    SelectionContainer { Text(improve.code.orEmpty(), style = MaterialTheme.typography.titleMedium) }
                    Problem(improve)
                }
            }
        },
    )
}
