package com.ael.rafiqi

import dev.tilawa.TilawaEvent
import org.json.JSONArray
import org.json.JSONObject

/** Words worth checking again. [kind]: "left_out", "word" when something else was said ([heard], in Arabic letters), "vowel", or "mine" when the reader marked it. */
data class Alert(val kind: String, val words: IntRange, val heard: String = "")

/**
 * What the screen shows of one recitation, built from the engine's events one at a time. Words are counted from 0 through [surah].
 * [ayahs]: those the reader chose to recite. [saidRight]: the alerts the reader took back.
 */
data class Take(
    val surah: Surah, val ayahs: IntRange = 1..surah.ayahs.size, val at: Int? = null, val judged: List<IntRange> = emptyList(), val toCheck: List<Alert> = emptyList(), val saidRight: List<Alert> = emptyList(),
) {
    /** From the first word recited to the last. */
    val span = if (judged.isEmpty()) null else judged.first().first..judged.last().last
    val heard = judged.sumOf { it.count() } - toCheck.filter { it.kind == "left_out" }.sumOf { it.words.count() }

    /** What there is to show of it on [words]. */
    fun within(words: IntRange) = copy(
        at = at?.takeIf { it in words },
        judged = judged.mapNotNull { it.and(words) },
        toCheck = toCheck.mapNotNull { it.within(words) },
        saidRight = saidRight.mapNotNull { it.within(words) },
    )

    /** The reader's own word on word [at], once the recitation is over: a red word was right, another one was a mistake. Said again, it is taken back. */
    fun correct(at: Int): Take {
        val red = toCheck.find { at in it.words }
        val right = saidRight.find { at in it.words }
        return when {
            red?.kind == "mine" -> copy(toCheck = toCheck - red)
            red != null -> copy(toCheck = toCheck - red, saidRight = saidRight + red)
            else -> copy(toCheck = (toCheck + (right ?: Alert("mine", at..at))).sortedBy { it.words.first }, saidRight = saidRight - setOfNotNull(right))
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
            copy(judged = check.getJSONArray("judged").map { getJSONArray(it).let { run -> start + run.getInt(0)..start + run.getInt(1) } }, toCheck = alerts(check.getJSONArray("words"), start))
        }
        else -> this
    }
}

private fun Alert.within(run: IntRange) = words.and(run)?.let { copy(words = it) }

private fun IntRange.and(other: IntRange) = (maxOf(first, other.first)..minOf(last, other.last)).takeUnless { it.isEmpty() }

private fun <T> JSONArray.map(read: JSONArray.(Int) -> T) = List(length()) { read(it) }

/** One alert for each word, or for each passage when neighbouring words were left out. */
private fun alerts(words: JSONArray, start: Int): List<Alert> = words.map { getJSONObject(it) }.fold(emptyList()) { all, w ->
    val kind = w.getString("kind")
    val at = start + w.getInt("at")
    val last = all.lastOrNull()
    if (kind == "left_out" && last?.kind == kind && last.words.last == at - 1) all.dropLast(1) + last.copy(words = last.words.first..at)
    else all + Alert(kind, at..at, if (kind == "word") arabic(w.getString("heard")) else "")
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
