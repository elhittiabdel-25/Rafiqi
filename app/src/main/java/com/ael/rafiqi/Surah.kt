package com.ael.rafiqi

import dev.tilawa.WordRef

const val SURAH = 93

const val BASMALA = "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ"

/** Ad-Duha exactly as in the engine's own reference (Tanzil's Uthmani text): alerts name a word by its place in this text. */
val AYAHS: List<List<String>> = listOf(
    "وَٱلضُّحَىٰ",
    "وَٱلَّيْلِ إِذَا سَجَىٰ",
    "مَا وَدَّعَكَ رَبُّكَ وَمَا قَلَىٰ",
    "وَلَلْـَٔاخِرَةُ خَيْرٌۭ لَّكَ مِنَ ٱلْأُولَىٰ",
    "وَلَسَوْفَ يُعْطِيكَ رَبُّكَ فَتَرْضَىٰٓ",
    "أَلَمْ يَجِدْكَ يَتِيمًۭا فَـَٔاوَىٰ",
    "وَوَجَدَكَ ضَآلًّۭا فَهَدَىٰ",
    "وَوَجَدَكَ عَآئِلًۭا فَأَغْنَىٰ",
    "فَأَمَّا ٱلْيَتِيمَ فَلَا تَقْهَرْ",
    "وَأَمَّا ٱلسَّآئِلَ فَلَا تَنْهَرْ",
    "وَأَمَّا بِنِعْمَةِ رَبِّكَ فَحَدِّثْ",
).map { it.split(" ") }

val WORDS: List<WordRef> = AYAHS.flatMapIndexed { a, words -> words.indices.map { WordRef(SURAH, a + 1, it + 1) } }
