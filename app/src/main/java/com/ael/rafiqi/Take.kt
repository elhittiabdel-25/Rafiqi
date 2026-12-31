package com.ael.rafiqi

import dev.tilawa.TilawaEvent
import org.json.JSONArray
import org.json.JSONObject

/** Words worth checking again. [kind]: "left_out", "word" when something else was said ([heard], in Arabic letters), "vowel", or "mine" when the reader marked it. */
data class Alert(val kind: String, val words: IntRange, val heard: String = "")

/**
 * What the screen shows of one recitation, built from the engine's events one at a time. Words are counted from 0 through [surah].
 * [ayahs]: those the reader chose to recite. [red]: the engine's alerts, one for each word. [right] and [mine]: the reader's own
 * verdicts, kept apart because the engine sends all of its own again and again: red words that were right, and words that were wrong.
 */
data class Take(
    val surah: Surah, val ayahs: IntRange = 1..surah.ayahs.size, val at: Int? = null, val judged: List<IntRange> = emptyList(), val red: List<Alert> = emptyList(),
    val right: Set<Int> = emptySet(), val mine: Set<Int> = emptySet(),
) {
    val toCheck = (passages(red.filter { it.words.first !in right }) + (mine - red.map { it.words.first }.toSet()).map { Alert("mine", it..it) }).sortedBy { it.words.first }
    /** The alerts the reader took back. */
    val saidRight = passages(red.filter { it.words.first in right })

    /** From the first word recited to the last. */
    val span = if (judged.isEmpty()) null else judged.first().first..judged.last().last
    /** Every chosen word was heard, and nothing is left to check. */
    val perfect = toCheck.isEmpty() && span == surah.first(ayahs.first)..surah.last(ayahs.last)
    val heard = judged.sumOf { it.count() } - toCheck.filter { it.kind == "left_out" }.sumOf { it.words.count() }

    /** What there is to show of it on [words]. */
    fun within(words: IntRange) = copy(
        at = at?.takeIf { it in words },
        judged = judged.mapNotNull { it.and(words) },
        red = red.filter { it.words.first in words },
        right = right.filterTo(HashSet()) { it in words },
        mine = mine.filterTo(HashSet()) { it in words },
    )

    /** The reader's own word on word [at]: a red word was right, another one was a mistake. Said again, it is taken back. */
    fun correct(at: Int): Take {
        val alert = toCheck.find { at in it.words }
        val back = saidRight.find { at in it.words }
        return when {
            alert?.kind == "mine" -> copy(mine = mine - at)
            alert != null -> copy(right = right + alert.words, mine = mine - alert.words.toSet())
            back != null -> copy(right = right - back.words.toSet())
            else -> copy(mine = mine + at)
        }
    }

    /** What Rafiqi marked and what the reader says about it, as text to go with the recording. */
    fun report(version: String): String {
        fun line(a: Alert) = "${surah.title.number}:${surah.ayahOf(a.words.first)}:${a.words.first - surah.first(surah.ayahOf(a.words.first)) + 1} " +
            a.words.joinToString(" ") { surah[it] } + " (${a.kind}${if (a.heard.isEmpty()) "" else ", sounded like ${a.heard}"})"
        fun part(title: String, alerts: List<Alert>) = "$title\n" + if (alerts.isEmpty()) "none\n" else alerts.joinToString("") { line(it) + "\n" }
        val (mine, red) = toCheck.partition { it.kind == "mine" }
        return "Rafiqi $version, ${surah.title.number}. ${surah.title.name}" + span?.let { ", ayahs ${surah.ayahOf(it.first)} to ${surah.ayahOf(it.last)}" }.orEmpty() + "\n(surah:ayah:word)\n\n" +
            listOf(part("Marked by Rafiqi:", red), part("Marked by Rafiqi, but said right:", saidRight), part("Mistakes Rafiqi missed:", mine)).joinToString("\n")
    }

    private val start get() = surah.first(ayahs.first)

    operator fun plus(e: TilawaEvent): Take = when {
        e is TilawaEvent.Position -> {
            val word = e.observed.firstOrNull()?.word
            if (e.state != "locked" || word == null || word.surah != surah.title.number) this else copy(at = surah.at(word.ayah, word.word))
        }
        // From Rafiqi's own check, at the end of assets/tilawa/tilawa-embedded.js: everything it has judged so far. It counts
        // words from the first one of the chosen ayahs.
        e is TilawaEvent.Other && e.type == "check" -> JSONObject(e.json).let { check ->
            copy(judged = check.getJSONArray("judged").map { getJSONArray(it).let { run -> start + run.getInt(0)..start + run.getInt(1) } }, red = alerts(check.getJSONArray("words"), start))
        }
        else -> this
    }
}

private fun IntRange.and(other: IntRange) = (maxOf(first, other.first)..minOf(last, other.last)).takeUnless { it.isEmpty() }

private fun <T> JSONArray.map(read: JSONArray.(Int) -> T) = List(length()) { read(it) }

private fun alerts(words: JSONArray, start: Int): List<Alert> = words.map { getJSONObject(it) }.map { w ->
    val kind = w.getString("kind")
    Alert(kind, start + w.getInt("at")..start + w.getInt("at"), if (kind == "word") arabic(w.getString("heard")) else "")
}

/** Neighbouring words that were left out become one alert. */
private fun passages(alerts: List<Alert>): List<Alert> = alerts.fold(emptyList()) { all, a ->
    val last = all.lastOrNull()
    if (a.kind == "left_out" && last?.kind == a.kind && last.words.last == a.words.first - 1) all.dropLast(1) + last.copy(words = last.words.first..a.words.last) else all + a
}

/** The engine's sounds in Arabic writing: يaزiدكa is يَزِدْكَ. It doesn't hear doubled letters, so there is no shadda. */
internal fun arabic(sounds: String) = buildString {
    val letters = sounds.replace("ءA", "آ")
    letters.forEachIndexed { i, sound ->
        val next = letters.getOrNull(i + 1)
        append(VOWELS[sound] ?: when (sound) {
            'ں' -> "ن"
            'ء' -> when (next) {
                'i', 'I' -> if (i == 0) "إ" else "ئ"
                'u', 'U' -> if (i == 0) "أ" else "ؤ"
                'a' -> "أ"
                else -> "ء"
            }
            else -> "$sound"
        })
        if (sound !in VOWELS && sound != 'آ' && next != null && next !in VOWELS) append('\u0652') // sukun
    }
}

private val VOWELS = mapOf('a' to "\u064E", 'i' to "\u0650", 'u' to "\u064F", 'A' to "\u064Eا", 'I' to "\u0650ي", 'U' to "\u064Fو")
