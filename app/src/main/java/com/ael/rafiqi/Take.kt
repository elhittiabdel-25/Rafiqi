package com.ael.rafiqi

import dev.tilawa.TilawaEvent
import dev.tilawa.WordRef

/** Words worth checking again. [kind] is the engine's class for it: "omitted_word", "short_vowel"… */
data class Alert(val kind: String, val words: List<WordRef>) {
    val isLeftOut get() = kind == "omitted_word" || kind == "skipped_passage"
}

/** What the screen shows of one recitation, built from the engine's events one at a time. */
data class Take(
    val heard: Set<WordRef> = emptySet(),
    val at: WordRef? = null,
    private val alerts: Map<String, Alert> = emptyMap(),
    private val runStart: WordRef? = null,
) {
    private val leftOut = alerts.values.filter { it.isLeftOut }.flatMap { it.words }.toSet()

    val recited: Set<WordRef> = heard - leftOut

    /** In the order of the surah. A word that was left out has no sounds to judge. */
    val toCheck: List<Alert> = alerts.values.filter { it.isLeftOut || it.words.none(leftOut::contains) }.sortedBy { WORDS.indexOf(it.words.first()) }

    operator fun plus(e: TilawaEvent): Take = when (e) {
        is TilawaEvent.Position -> {
            val best = e.observed.firstOrNull()
            if (e.state != "locked" || best == null || best.word !in WORDS) this
            else copy(heard = heard - e.withdrawn.toSet() + words(best.spanStart, best.word), at = best.word, runStart = best.spanStart)
        }
        // Shown once confirmed, or as soon as a left-out word is "due"; taken down if the reader goes back and says it.
        is TilawaEvent.Checker -> when {
            e.location !in WORDS -> this
            e.state == "confirmed" || e.due -> if (e.id in alerts) this else copy(alerts = alerts + (e.id to Alert(e.errorClass, extent(e))))
            e.state == "suspected" -> this
            else -> copy(alerts = alerts - e.id)
        }
        else -> this
    }

    /** The engine names only the first word of a skipped passage: it ends where the reader picked up again. */
    private fun extent(e: TilawaEvent.Checker): List<WordRef> {
        val from = WORDS.indexOf(e.location)
        val resumed = listOfNotNull(runStart, at).map { WORDS.indexOf(it) }.firstOrNull { it > from }
        return if (e.errorClass != "skipped_passage" || resumed == null) listOf(e.location) else WORDS.subList(from, resumed)
    }

    private fun words(first: WordRef, last: WordRef) = WORDS.subList(WORDS.indexOf(first).coerceAtLeast(0), WORDS.indexOf(last) + 1)
}
