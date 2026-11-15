package com.pla.tts

class PiperG2P(private val phonemeIdMap: Map<String, IntArray>) {

    fun textToPhonemeIds(text: String): LongArray {
        val phonemes = textToPhonemes(text)
        val ids = ArrayList<Long>(phonemes.size + 2)
        phonemeIdMap["^"]?.firstOrNull()?.let { ids.add(it.toLong()) }
        for (p in phonemes) {
            val id = phonemeIdMap[p]?.firstOrNull() ?: continue
            ids.add(id.toLong())
        }
        phonemeIdMap["$"]?.firstOrNull()?.let { ids.add(it.toLong()) }
        return ids.toLongArray()
    }

    fun textToPhonemes(text: String): List<String> {
        val lower = text.lowercase()
        val out = ArrayList<String>()
        var i = 0
        while (i < lower.length) {
            val c = lower[i]
            if (c.isWhitespace()) {
                phonemeIdMap[" "]?.let { out.add(" ") }
                i++; continue
            }
            if (i + 1 < lower.length) {
                val two = lower.substring(i, i + 2)
                val ipa = when (two) {
                    "ng" -> "ŋ"; "ny" -> "ɲ"; "sy" -> "ʃ"; "kh" -> "x"
                    else -> null
                }
                if (ipa != null) { out.add(ipa); i += 2; continue }
            }
            val ipa = when (c) {
                'a' -> "a"; 'b' -> "b"; 'c' -> "tʃ"; 'd' -> "d"
                'e' -> "e"; 'f' -> "f"; 'g' -> "g"; 'h' -> "h"
                'i' -> "i"; 'j' -> "dʒ"; 'k' -> "k"; 'l' -> "l"
                'm' -> "m"; 'n' -> "n"; 'o' -> "o"; 'p' -> "p"
                'q' -> "k"; 'r' -> "r"; 's' -> "s"; 't' -> "t"
                'u' -> "u"; 'v' -> "v"; 'w' -> "w"; 'x' -> "ks"
                'y' -> "j"; 'z' -> "z"
                ',', '.' -> ","
                '?', '!' -> "."
                else -> null
            }
            if (ipa != null) out.add(ipa)
            i++
        }
        return out
    }
}