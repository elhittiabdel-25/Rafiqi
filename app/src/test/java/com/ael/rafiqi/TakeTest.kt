package com.ael.rafiqi

import dev.tilawa.TilawaEvent
import dev.tilawa.WordRef
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** The .jsonl files are the engine's real events for recitations of Ad-Duha, some with a mistake cut in
 * (captured on a computer with @tilawa/core 3.0.0 and the app's own settings). */
class TakeTest {
    private fun replay(name: String) = File("src/test/resources/$name.jsonl").readLines().map(TilawaEvent::parse).fold(Take(), Take::plus)

    private fun Take.found() = toCheck.map { a -> a.kind to a.words.map { it.ayah to it.word } }

    @Test fun `the surah on screen is the engine's own text, word for word`() {
        val reference = JSONObject(File("src/main/assets/engine/reference.json").readText())
        val dict = reference.getJSONArray("dict")
        val ayahs = reference.getJSONArray("packedAyahs").let { a -> List(a.length()) { a.getJSONArray(it) } }
        fun text(surah: Int) = ayahs.filter { it.getInt(0) == surah }.map { a -> a.getJSONArray(2).let { w -> List(w.length()) { dict.getJSONArray(w.getInt(it)).getString(0) } } }
        assertEquals(text(SURAH), AYAHS)
        assertEquals(text(1).first().joinToString(" "), BASMALA)
    }

    @Test fun `a good recitation lights every word and raises nothing`() {
        val take = replay("clean")
        assertEquals(WORDS.toSet(), take.recited)
        assertEquals(emptyList<Any>(), take.found())
    }

    @Test fun `a skipped ayah is marked whole`() {
        val take = replay("skipped_ayah_7")
        assertEquals(listOf("skipped_passage" to listOf(7 to 1, 7 to 2, 7 to 3)), take.found())
        assertEquals(WORDS.filter { it.ayah != 7 }.toSet(), take.recited)
    }

    @Test fun `a word left out is marked, and only that word`() {
        val take = replay("left_out_9_3")
        assertEquals(listOf("omitted_word" to listOf(9 to 3)), take.found())
        assertEquals(39, take.recited.size)
    }

    @Test fun `a wrong vowel is marked`() = assertEquals(listOf("short_vowel" to listOf(11 to 3)), replay("vowel_11_3").found())

    @Test fun `a word the reader goes back for is taken off the list`() {
        val due = TilawaEvent.Checker("1", 0, "suspected", "omitted_word", WordRef(SURAH, 9, 3), null, null, .9, null, due = true, json = "")
        val shown = Take() + due
        assertEquals(1, shown.toCheck.size)
        assertEquals(0, (shown + due.copy(state = "resolved", due = false)).toCheck.size)
    }

    @Test fun `reciting on into the next surah changes nothing`() {
        val past = TilawaEvent.Checker("1", 0, "confirmed", "wrong_word", WordRef(SURAH + 1, 1, 1), null, null, .9, null, due = false, json = "")
        assertEquals(Take(), Take() + past)
    }
}
