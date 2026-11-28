package com.pla.tts

class TextNormalizer(private val emoji: EmojiReader, private val settings: PlaSettings) {
    fun normalize(input: String): String {
        var s = input
        if (settings.readEmoji) s = emoji.replace(s)
        s = s.replace(Regex("Rp\\s?([\\d.]+)")) { " ${IndonesianNumber.toWords(it.groupValues[1].replace(".", "").toLongOrNull() ?: 0)} rupiah " }
        s = s.replace(Regex("\\b\\d{1,3}(\\.\\d{3})+(,\\d+)?\\b")) { IndonesianNumber.toWords(it.value.replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0) }
        s = s.replace(Regex("\\b\\d+\\b")) { IndonesianNumber.toWords(it.value.toLongOrNull() ?: 0) }
        s = s.replace(Regex("\\bJl\\."), "Jalan").replace(Regex("\\bDr\\."), "Dokter")
        s = s.replace(Regex("\\bDsb\\."), "dan sebagainya").replace(Regex("\\bDll\\."), "dan lain-lain")
        s = s.replace(Regex("\\bYth\\."), "Yang terhormat").replace(Regex("\\bNo\\."), "Nomor")
        s = s.replace(Regex("\\bKg\\b"), "kilogram").replace(Regex("\\bKm\\b"), "kilometer")
        if (settings.readPunctuation) { s = s.replace(",", " koma ").replace(".", " titik ").replace("?", " tanda tanya ").replace("!", " tanda seru ") }
        return s.replace(Regex("\\s+"), " ").trim()
    }
}