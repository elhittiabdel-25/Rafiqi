package com.ael.rafiqi

import org.json.JSONArray
import org.json.JSONObject

/** A word that was red, by its place in the surah. */
data class Missed(val at: Int, val ayah: Int, val word: String)

/** One recitation as the history keeps it: the words from [first] to [last] of a surah, and those that stayed red after the reader's corrections. */
data class Past(val time: Long, val surah: Int, val ayahs: IntRange, val first: Int, val last: Int, val heard: Int, val missed: List<Missed>) {
    fun json(): String = JSONObject().put("time", time).put("surah", surah).put("from", ayahs.first).put("to", ayahs.last).put("first", first).put("last", last).put("heard", heard)
        .put("missed", JSONArray(missed.map { JSONArray(listOf(it.at, it.ayah, it.word)) })).toString()
}

/** Null when nothing was heard. */
fun Take.past(time: Long): Past? = span?.let { span ->
    Past(
        time, surah.title.number, surah.ayahOf(span.first)..surah.ayahOf(span.last), span.first, span.last, heard,
        toCheck.flatMap { it.words }.distinct().map { Missed(it, surah.ayahOf(it), surah[it]) },
    )
}

/** The file has one recitation on each line, the latest first. */
fun readHistory(lines: String): List<Past> = lines.lines().filter { it.isNotBlank() }.map { line ->
    val o = JSONObject(line)
    val missed = o.getJSONArray("missed")
    Past(
        o.getLong("time"), o.getInt("surah"), o.getInt("from")..o.getInt("to"), o.getInt("first"), o.getInt("last"), o.getInt("heard"),
        List(missed.length()) { i -> missed.getJSONArray(i).let { Missed(it.getInt(0), it.getInt(1), it.getString(2)) } },
    )
}

/** Neighbouring [words] of a surah that were missed [times] of the last [of] times they were recited. */
data class Weak(val surah: Int, val words: List<Missed>, val times: Int, val of: Int)

/** The words missed at least twice in the last five recitations that had them, the weakest first. A word said right often enough leaves the list by itself. */
fun List<Past>.weakest(): List<Weak> = groupBy { it.surah }.flatMap { (surah, all) ->
    all.flatMap { it.missed }.distinctBy { it.at }.sortedBy { it.at }.mapNotNull { word ->
        val last = all.filter { word.at in it.first..it.last }.take(5)
        val times = last.count { past -> past.missed.any { it.at == word.at } }
        if (times < 2) null else Weak(surah, listOf(word), times, last.size)
    }.fold(emptyList<Weak>()) { runs, next ->
        val run = runs.lastOrNull()
        val joins = run != null && run.words.last().let { it.at == next.words[0].at - 1 && it.ayah == next.words[0].ayah } && run.times == next.times && run.of == next.of
        if (joins) runs.dropLast(1) + run!!.copy(words = run.words + next.words) else runs + next
    }
}.sortedByDescending { it.times }
