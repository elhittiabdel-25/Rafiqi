package com.ael.rafiqi

import java.io.File
import org.json.JSONArray

const val BASMALA = "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ"

/** A surah in the list to choose from. [megabytes]: the size of Al-Husary's recitation of it. [words]: how many each ayah has. */
data class Title(val number: Int, val name: String, val arabic: String, val ayahs: Int, val megabytes: Int, val words: List<Int>)

/** Its lines hold a surah's name, its Arabic name, its number of ayahs, the megabytes of its recitation and the number of words of each ayah. */
fun readTitles(tsv: String): List<Title> = tsv.trim().lines().mapIndexed { i, line ->
    line.split('\t').let { (name, arabic, ayahs, megabytes, words) -> Title(i + 1, name, arabic, ayahs.toInt(), megabytes.toInt(), words.split(' ').map { it.toInt() }) }
}

/** The text of a surah: for each ayah, its words. Words are also counted from 0 through the whole surah, as the check counts them. */
class Surah(val title: Title, val ayahs: List<List<String>>) {
    private val starts = ayahs.runningFold(0) { at, words -> at + words.size }
    val size = starts.last()

    fun first(ayah: Int) = starts[ayah - 1]
    fun last(ayah: Int) = starts[ayah] - 1
    fun at(ayah: Int, word: Int) = first(ayah) + word - 1
    fun ayahOf(at: Int) = starts.indexOfLast { it <= at } + 1
    operator fun get(at: Int) = ayahOf(at).let { ayahs[it - 1][at - first(it)] }

    /** Runs of [ayahs] of 40 words or more: the screen shows a long surah in such passages, so it only draws those in view. */
    fun passages(ayahs: IntRange): List<IntRange> = buildList {
        var from = ayahs.first
        for (ayah in ayahs) if (starts[ayah] - first(from) >= 40 || ayah == ayahs.last) { add(from..ayah); from = ayah + 1 }
    }
}

/** Reads a surah from the engine's own reference (Tanzil's Uthmani text), so that alerts name words by their place in the same text. */
fun readSurah(reference: File, title: Title): Surah {
    val all = reference.readText()
    fun start(surah: Int) = all.indexOf("""{"s":$surah,"a":1,""")
    val end = if (title.number < 114) start(title.number + 1) - 1 else all.lastIndexOf("]")
    val ayahs = JSONArray("[${all.substring(start(title.number), end)}]")
    return Surah(title, List(ayahs.length()) { a -> ayahs.getJSONObject(a).getJSONArray("w").let { w -> List(w.length(), w::getString) } })
}
