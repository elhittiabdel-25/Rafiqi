package com.ael.rafiqi

import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class PlanTest {
    private val titles = readTitles(File("src/main/assets/surahs.tsv").readText())
    private val duha = titles[92]
    private val start = LocalDate.of(2027, 1, 1).toEpochDay()

    /** A recitation of Ad-Duha by heart, [day] days after the start. */
    private fun past(day: Int, heart: IntRange? = 1..11, wrong: Int? = null, surah: Int = 93, ayahs: IntRange = heart ?: 1..11) = Past(
        LocalDate.ofEpochDay(start + day).atTime(21, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        surah, ayahs, 0, 39, 40, listOfNotNull(wrong?.let { Missed(5, it, "x") }), heart,
    )
    private fun history(vararg oldestFirst: Past) = oldestFirst.reversed()
    private fun List<Past>.due(ayah: Int) = memory().getValue(93).getValue(ayah).due - start

    @Test fun `the list of surahs knows the words of each ayah`() {
        assertEquals(77433, titles.sumOf { it.words.sum() })
        assertEquals(true, titles.all { it.words.size == it.ayahs })
    }

    @Test fun `what is recited well by heart comes back after 1, 3, 7 and 30 days`() {
        assertEquals(1, history(past(0)).due(1))
        assertEquals(4, history(past(0), past(1)).due(1))
        assertEquals(11, history(past(0), past(1), past(4)).due(1))
        assertEquals(41, history(past(0), past(1), past(4), past(11)).due(1))
        assertEquals("30 days stay 30 days", 71, history(past(0), past(1), past(4), past(11), past(41)).due(1))
        assertEquals("too early changes nothing", 4, history(past(0), past(1), past(2)).due(1))
    }

    @Test fun `a mistake brings its ayah back the next day, and only that one`() {
        val all = history(past(0), past(1), past(4, wrong = 9))
        assertEquals(5, all.due(9))
        assertEquals(false, all.memory().getValue(93).getValue(9).known)
        assertEquals(11, all.due(8))
        assertEquals("right again on the same day: known, and back tomorrow", Memory(0, start + 5, true), history(past(4, wrong = 9), past(4)).memory().getValue(93)[9])
        assertEquals("with the words in sight nothing is proven", emptyMap<Int, Any>(), history(past(0, heart = null)).memory())
    }

    @Test fun `the reviews of a day - the longest waiting first, about five minutes, whole ayahs`() {
        val all = history(past(0, 1..11), past(1, 1..3), past(0, 1..7, surah = 1)).memory()
        assertEquals(emptyList<Review>(), all.reviews(titles, start))
        assertEquals(setOf(Review(duha, 4..11), Review(titles[0], 1..7)), all.reviews(titles, start + 1).toSet())
        assertEquals("ayahs 1 to 3 are not due yet", 1..11, all.reviews(titles, start + 4).flatMap { r -> r.ayahs.filter { r.title == duha } }.sorted().let { it.first()..it.last() })
        val long = history(past(0, 1..286, surah = 2)).memory().reviews(titles, start + 1)
        assertEquals(1, long.size)
        assertEquals(true, long[0].ayahs.first == 1 && long[0].words in 200..260)
        assertEquals("an ayah longer than that comes alone", listOf(282..282), history(past(0, 282..283, surah = 2)).memory().reviews(titles, start + 1, 50).map { it.ayahs })
    }

    @Test fun `days in a row, with one day of rest a week`() {
        fun days(vararg days: Int) = history(*days.map { past(it) }.toTypedArray())
        assertEquals(0, emptyList<Past>().streak(start))
        assertEquals(3, days(0, 1, 2).streak(start + 2))
        assertEquals("today is not over", 3, days(0, 1, 2).streak(start + 3))
        assertEquals("yesterday can be the day of rest", 3, days(0, 1, 2).streak(start + 4))
        assertEquals(0, days(0, 1, 2).streak(start + 5))
        assertEquals(4, days(0, 1, 3, 4).streak(start + 4))
        assertEquals("a second one in the same week starts again", 1, days(0, 2, 4).streak(start + 4))
        assertEquals("a week later is fine", 8, days(0, 2, 3, 4, 5, 6, 7, 9).streak(start + 9))
        assertEquals("twice in a day is one day", 1, days(0, 0).streak(start))
    }

    @Test fun `ayahs of a day count once`() = assertEquals(11, history(past(0, 1..5), past(0), past(1)).ayahsOn(start))

    @Test fun `a lesson goes through Ad-Duha to its end`() {
        val steps = generateSequence(Lesson(93, 1, 11)) { it.next(duha) }.toList()
        assertEquals("ayahs 1 to 3 are short, so they go together", 1..3, steps[0].passage(duha))
        assertEquals(listOf(Step.Listen, Step.Read, Step.Half, Step.Heart, Step.Listen), steps.take(5).map { it.step })
        assertEquals((1..11).toList(), steps.filter { it.step == Step.Read }.flatMap { it.passage(duha) })
        assertEquals(1..11, steps.last().passage(duha))
        assertEquals(Step.Join, steps.last().step)
        assertEquals(steps, steps.map { readLesson(it.toString()) })
        assertEquals("one ayah alone", 4, generateSequence(Lesson(2, 255, 255)) { it.next(titles[1]) }.count())
        val long = generateSequence(Lesson(2, 1, 286)) { it.next(titles[1]) }.filter { it.step == Step.Join }.map { it.passage(titles[1]) }.last()
        assertEquals("only some of the ayahs before join in a long surah", true, long.first > 280)
    }
}
