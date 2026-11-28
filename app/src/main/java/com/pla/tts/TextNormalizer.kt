package com.pla.tts

class TextNormalizer(
    private val emoji: EmojiReader,
    private val settings: PlaSettings
) {
    fun normalize(input: String): String {
        var s = input

        if (settings.readEmoji) s = emoji.replace(s)

        s = s.replace(Regex("Rp\\s?([\\d.]+)")) { m ->
            val num = m.groupValues[1].replace(".", "").toLongOrNull() ?: 0
            " ${IndonesianNumber.toWords(num)} rupiah "
        }
        s = s.replace(Regex("\\b\\d{1,3}(\\.\\d{3})+(,\\d+)?\\b")) { m ->
            IndonesianNumber.toWords(m.value.replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0)
        }
        s = s.replace(Regex("\\b\\d+\\b")) { m ->
            IndonesianNumber.toWords(m.value.toLongOrNull() ?: 0)
        }

        s = s.replace(Regex("\\bJl\\."), "Jalan")
        s = s.replace(Regex("\\bDr\\."), "Dokter")
        s = s.replace(Regex("\\bDsb\\."), "dan sebagainya")
        s = s.replace(Regex("\\bDll\\."), "dan lain-lain")
        s = s.replace(Regex("\\bYth\\."), "Yang terhormat")
        s = s.replace(Regex("\\bSdr\\."), "Saudara")
        s = s.replace(Regex("\\bTgl\\."), "Tanggal")
        s = s.replace(Regex("\\bNo\\."), "Nomor")
        s = s.replace(Regex("\\bKg\\b"), "kilogram")
        s = s.replace(Regex("\\bKm\\b"), "kilometer")
        s = s.replace(Regex("\\bCm\\b"), "sentimeter")
        s = s.replace(Regex("\\bMm\\b"), "milimeter")

        if (settings.readPunctuation) {
            s = s.replace(",", " koma ")
            s = s.replace(".", " titik ")
            s = s.replace("?", " tanda tanya ")
            s = s.replace("!", " tanda seru ")
        }

        return s.replace(Regex("\\s+"), " ").trim()
    }
}