package com.ael.rafiqi

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// What to recite today, worked out from the history alone: a correction or a cleared history needs no second place to update.

/** An ayah recited well by heart comes back after so many days, a longer time each time. After a mistake it starts again. */
private val GAPS = listOf(1, 3, 7, 30)

/** How well an ayah is held. [known]: it was right the last time it was recited by heart. [due]: the day to review it, counted from 1970. */
data class Memory(val step: Int, val due: Long, val known: Boolean) {
    /** 1 until the review is due, then slowly less. */
    fun freshness(today: Long) = if (today <= due) 1f else maxOf(.3f, 1 - (today - due) / 30f)
}

fun day(time: Long): Long = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
fun today(): Long = LocalDate.now().toEpochDay()

/** For each surah, the ayahs that were recited by heart. */
fun List<Past>.memory(): Map<Int, Map<Int, Memory>> {
    val all = HashMap<Int, HashMap<Int, Memory>>()
    for (past in asReversed()) {
        val day = day(past.time)
        val wrong = past.missed.mapTo(HashSet()) { it.ayah }
        for (ayah in past.heart ?: continue) {
            val surah = all.getOrPut(past.surah) { HashMap() }
            val old = surah[ayah]
            surah[ayah] = when {
                ayah in wrong -> Memory(0, day + GAPS[0], false)
                old == null || !old.known -> Memory(0, day + GAPS[0], true)
                day >= old.due -> minOf(old.step + 1, GAPS.lastIndex).let { Memory(it, day + GAPS[it], true) }
                else -> old // recited again before its day: that proves little
            }
        }
    }
    return all
}

/** Some ayahs to recite by heart today. */
data class Review(val title: Title, val ayahs: IntRange) {
    val words get() = ayahs.sumOf { title.words[it - 1] }
}

/** The ayahs that are due, those waiting longest first, up to about [budget] words: 200 take 5 minutes. */
fun Map<Int, Map<Int, Memory>>.reviews(titles: List<Title>, today: Long, budget: Int = 200): List<Review> {
    val runs = flatMap { (surah, ayahs) ->
        ayahs.filterValues { it.due <= today }.keys.sorted().fold(emptyList<IntRange>()) { runs, ayah ->
            val run = runs.lastOrNull()
            if (run != null && run.last == ayah - 1) runs.dropLast(1) + listOf(run.first..ayah) else runs + listOf(ayah..ayah)
        }.map { Review(titles[surah - 1], it) }
    }.sortedBy { run -> run.ayahs.minOf { getValue(run.title.number).getValue(it).due } }
    var left = budget
    return runs.mapNotNull { run ->
        if (left <= 0) return@mapNotNull null
        val fits = run.ayahs.takeWhile { ayah -> (left > 0).also { left -= run.title.words[ayah - 1] } }
        run.copy(ayahs = fits.first()..fits.last())
    }
}

/** How many different ayahs were recited on a [day]. */
fun List<Past>.ayahsOn(day: Long) = filter { day(it.time) == day }.flatMap { past -> past.ayahs.map { past.surah to it } }.distinct().size

/** The days in a row with a recitation. One missed day a week is a day of rest, and today only counts once something was recited. */
fun List<Past>.streak(today: Long): Int {
    var count = 0
    var last = Long.MIN_VALUE / 2
    var rest = Long.MIN_VALUE / 2
    fun follows(day: Long) = day - last <= 1 || day - last == 2L && last + 1 - rest >= 7
    for (day in map { day(it.time) }.distinct().sorted()) {
        if (!follows(day)) count = 0 else if (day - last == 2L) rest = last + 1
        count++
        last = day
    }
    return if (follows(today)) count else 0
}

/** The steps to learn an ayah by heart: hear it, read it, with half of the words hidden, with all of them hidden, then together with those before it. */
enum class Step { Listen, Read, Half, Heart, Join }

/** Learning the ayahs [from] to [to] of a surah by heart, a few words at a time; [ayah] is the first of those being learned now. */
data class Lesson(val surah: Int, val from: Int, val to: Int, val ayah: Int = from, val step: Step = Step.Listen) {
    /** The ayahs being learned now: one, or a few very short ones. */
    fun unit(title: Title): IntRange {
        var last = ayah
        while (last < to && (ayah..last).sumOf { title.words[it - 1] } < 5) last++
        return ayah..last
    }

    /** The ayahs to recite in this step. */
    fun passage(title: Title): IntRange {
        val unit = unit(title)
        var first = unit.first
        if (step == Step.Join) while (first > from && (first until unit.first).sumOf { title.words[it - 1] } < 40) first--
        return first..unit.last
    }

    /** Null when all is learned. */
    fun next(title: Title): Lesson? = when {
        step < Step.Heart -> copy(step = Step.entries[step.ordinal + 1])
        step == Step.Heart && ayah > from -> copy(step = Step.Join)
        unit(title).last < to -> copy(ayah = unit(title).last + 1, step = Step.Listen)
        else -> null
    }

    override fun toString() = "$surah $from $to $ayah $step"
}

fun readLesson(text: String) = text.split(' ').let { (surah, from, to, ayah, step) -> Lesson(surah.toInt(), from.toInt(), to.toInt(), ayah.toInt(), Step.valueOf(step)) }
