package com.ael.rafiqi

import dev.tilawa.TilawaEvent
import dev.tilawa.WordRef
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** The .jsonl files are the engine's real events for two recitations of Ad-Duha, captured on a computer with the app's own
 * script and model. The check behind the alerts has its own tests: tools/check.test.mjs. */
class TakeTest {
    private fun replay(name: String) = File("src/test/resources/$name.jsonl").readLines().map(TilawaEvent::parse).fold(Take(), Take::plus)

    private fun check(vararg words: String) = TilawaEvent.parse("""{"type":"check","v":1,"words":[${words.joinToString()}]}""")

    private fun leftOut(ayah: Int, word: Int) = """{"ayah":$ayah,"word":$word,"kind":"left_out","heard":""}"""

    @Test fun `the surah on screen is the engine's own text, word for word`() {
        val ayahs = JSONObject(File("src/main/assets/engine/reference.json").readText()).getJSONArray("ayahs").let { a -> List(a.length()) { a.getJSONObject(it) } }
        fun text(surah: Int) = ayahs.filter { it.getInt("s") == surah }.map { a -> a.getJSONArray("w").let { w -> List(w.length()) { w.getString(it) } } }
        assertEquals(text(SURAH), AYAHS)
        assertEquals(text(1).first().joinToString(" "), BASMALA)
    }

    @Test fun `a good recitation lights every word and raises nothing`() {
        val take = replay("clean")
        assertEquals(WORDS.toSet(), take.recited)
        assertEquals(emptyList<Alert>(), take.toCheck)
    }

    @Test fun `a skipped ayah is one alert, and none of it counts as recited`() {
        val take = replay("skipped_ayah_7")
        assertEquals(listOf(Alert("left_out", WORDS.filter { it.ayah == 7 })), take.toCheck)
        assertEquals(WORDS.filter { it.ayah != 7 }.toSet(), take.recited)
    }

    @Test fun `words left out apart from each other are two alerts`() {
        val take = Take() + check(leftOut(3, 2), leftOut(3, 4), leftOut(3, 5))
        assertEquals(listOf(listOf(3 to 2), listOf(3 to 4, 3 to 5)), take.toCheck.map { a -> a.words.map { it.ayah to it.word } })
    }

    @Test fun `a different word is shown with what was heard, until it is said right`() {
        val wrong = Take() + check("""{"ayah":6,"word":2,"kind":"word","heard":"يaزiدكa"}""")
        assertEquals(listOf(Alert("word", listOf(WordRef(SURAH, 6, 2)), "يَزِدْكَ")), wrong.toCheck)
        assertEquals(emptyList<Alert>(), (wrong + check()).toCheck)
    }

    @Test fun `sounds are written the Arabic way`() {
        val written = mapOf("لءAخiرaتi" to "لْآخِرَتِ", "فaءaغشA" to "فَأَغْشَا", "سAءiلa" to "سَائِلَ", "ءiذA" to "إِذَا", "يaتIمaں" to "يَتِيمَن", "وaءuمiرتu" to "وَؤُمِرْتُ")
        assertEquals(written, written.mapValues { arabic(it.key) })
    }
}
