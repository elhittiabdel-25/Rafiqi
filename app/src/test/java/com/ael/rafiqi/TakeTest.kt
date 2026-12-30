package com.ael.rafiqi

import dev.tilawa.TilawaEvent
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The .jsonl files are the engine's real events for two recitations of Ad-Duha, captured on a computer with the app's own
 * script and model. The check behind the alerts has its own tests: tools/check.test.mjs. */
class TakeTest {
    private val assets = File("src/main/assets")
    private val titles = readTitles(File(assets, "surahs.tsv").readText())
    private fun surah(number: Int) = readSurah(File(assets, "engine/reference.json"), titles[number - 1])
    private val duha = surah(93)

    private fun replay(name: String) = File("src/test/resources/$name.jsonl").readLines().map(TilawaEvent::parse).fold(Take(duha), Take::plus)

    private fun check(judged: String, vararg words: String) = TilawaEvent.parse("""{"type":"check","v":2,"judged":$judged,"words":[${words.joinToString()}]}""")

    private fun leftOut(at: Int) = """{"at":$at,"kind":"left_out","heard":""}"""

    @Test fun `every surah on the list is in the text, whole`() {
        val ayahs = JSONObject(File(assets, "engine/reference.json").readText()).getJSONArray("ayahs").let { a -> List(a.length()) { a.getJSONObject(it) } }.groupBy { it.getInt("s") }
        assertEquals((1..114).toList(), titles.map { it.number })
        assertEquals(ayahs.mapValues { it.value.size }, titles.associate { it.number to it.ayahs })
        for (number in listOf(1, 2, 9, 93, 114)) {
            val surah = surah(number)
            assertEquals(ayahs.getValue(number).map { a -> a.getJSONArray("w").let { w -> List(w.length()) { w.getString(it) } } }, surah.ayahs)
            assertEquals((1..surah.ayahs.size).toList(), surah.passages.flatten())
            for (at in 0 until surah.size) assertEquals(at, surah.ayahOf(at).let { ayah -> surah.at(ayah, at - surah.first(ayah) + 1) })
        }
        assertEquals(surah(1).ayahs.first().joinToString(" "), BASMALA)
        assertEquals("Ad-Duha is one passage, as it always was", listOf(1..11), duha.passages)
    }

    @Test fun `a good recitation lights every word and raises nothing`() {
        val take = replay("clean")
        assertEquals(listOf(0..39), take.judged)
        assertEquals(emptyList<Alert>(), take.toCheck)
        assertEquals(39, take.at)
    }

    @Test fun `a skipped ayah is one alert, and none of it counts as heard`() {
        val take = replay("skipped_ayah_7")
        assertEquals(listOf(Alert("left_out", duha.at(7, 1)..duha.at(7, 3))), take.toCheck)
        assertEquals(37, take.heard)
    }

    @Test fun `words left out apart from each other are two alerts`() {
        assertEquals(listOf(5..5, 7..8), (Take(duha) + check("[[0,12]]", leftOut(5), leftOut(7), leftOut(8))).toCheck.map { it.words })
    }

    @Test fun `a different word is shown with what was heard, until it is said right`() {
        val wrong = Take(duha) + check("[[0,19]]", """{"at":19,"kind":"word","heard":"يaزiدكa"}""")
        assertEquals(listOf(Alert("word", 19..19, "يَزِدْكَ")), wrong.toCheck)
        assertEquals("يَجِدْكَ", duha[19])
        assertEquals(emptyList<Alert>(), (wrong + check("[[0,20]]")).toCheck)
    }

    @Test fun `a passage only knows what happened in it`() {
        val take = (Take(duha) + check("[[0,12],[20,30]]", leftOut(5), leftOut(6), leftOut(7))).copy(at = 30)
        val part = take.within(6..24)
        assertEquals(listOf(6..12, 20..24), part.judged)
        assertEquals(listOf(6..7), part.toCheck.map { it.words })
        assertEquals(null, part.at)
        assertTrue("a later word changes nothing here", part == (take + check("[[0,12],[20,31]]", leftOut(5), leftOut(6), leftOut(7))).within(6..24))
    }

    @Test fun `the reader takes an alert back, marks a word that was missed, and changes his mind`() {
        val take = Take(duha) + check("[[0,12]]", leftOut(5), leftOut(6), """{"at":9,"kind":"vowel","heard":""}""")
        val corrected = take.correct(6).correct(2)
        assertEquals(listOf(Alert("mine", 2..2), Alert("vowel", 9..9)), corrected.toCheck)
        assertEquals(listOf(Alert("left_out", 5..6)), corrected.saidRight)
        assertEquals("words he did say count as heard", take.heard + 2, corrected.heard)
        assertEquals(take, corrected.correct(2).correct(5))
        val report = corrected.report("1.2.8")
        assertTrue(report, "ayahs 1 to 4" in report && "but said right:\n93:3:2 ${duha[5]} ${duha[6]} (left_out)" in report && "missed:\n93:2:2 ${duha[2]} (mine)" in report)
    }

    @Test fun `what was recited of a long surah`() {
        assertEquals(null, Take(surah(2)).span)
        assertEquals(3..20, (Take(surah(2)) + check("[[3,9],[12,20]]")).span)
    }

    @Test fun `sounds are written the Arabic way`() {
        val written = mapOf("لءAخiرaتi" to "لْآخِرَتِ", "فaءaغشA" to "فَأَغْشَا", "سAءiلa" to "سَائِلَ", "ءiذA" to "إِذَا", "يaتIمaں" to "يَتِيمَن", "وaءuمiرتu" to "وَؤُمِرْتُ")
        assertEquals(written, written.mapValues { arabic(it.key) })
    }
}
