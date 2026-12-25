package com.ael.rafiqi

import dev.tilawa.TilawaEvent
import dev.tilawa.WordRef
import org.json.JSONObject

/** Words worth checking again. [kind]: "left_out", "word" when something else was said ([heard], in Arabic letters), or "vowel". */
data class Alert(val kind: String, val words: List<WordRef>, val heard: String = "")

/** What the screen shows of one recitation, built from the engine's events one at a time. */
data class Take(val heard: Set<WordRef> = emptySet(), val at: WordRef? = null, val toCheck: List<Alert> = emptyList()) {
    val recited: Set<WordRef> = heard - toCheck.filter { it.kind == "left_out" }.flatMap { it.words }.toSet()

    operator fun plus(e: TilawaEvent): Take = when {
        e is TilawaEvent.Position -> {
            val best = e.observed.firstOrNull()
            if (e.state != "locked" || best == null || best.word !in WORDS) this
            else copy(heard = heard - e.withdrawn.toSet() + words(best.spanStart, best.word), at = best.word)
        }
        // From Rafiqi's own check, at the end of assets/tilawa/tilawa-embedded.js: everything there is to check so far.
        e is TilawaEvent.Other && e.type == "check" -> copy(toCheck = alerts(JSONObject(e.json)))
        else -> this
    }

    private fun words(first: WordRef, last: WordRef) = WORDS.subList(WORDS.indexOf(first).coerceAtLeast(0), WORDS.indexOf(last) + 1)
}

/** One alert for each word, or for each passage when neighbouring words were left out. */
private fun alerts(check: JSONObject): List<Alert> {
    val found = check.getJSONArray("words").let { a -> List(a.length()) { a.getJSONObject(it) } }
    return found.fold(emptyList()) { all, w ->
        val kind = w.getString("kind")
        val word = WordRef(SURAH, w.getInt("ayah"), w.getInt("word"))
        val last = all.lastOrNull()
        if (kind == "left_out" && last?.kind == kind && WORDS.indexOf(last.words.last()) == WORDS.indexOf(word) - 1) {
            all.dropLast(1) + last.copy(words = last.words + word)
        } else {
            all + Alert(kind, listOf(word), if (kind == "word") arabic(w.getString("heard")) else "")
        }
    }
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
