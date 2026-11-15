package com.pla.tts

class TextNormalizer(
    private val emoji: EmojiReader,
    private val settings: PlaSettings
) {
    fun normalize(input: String): String {
        var s = input

        if (settings.readEmoji) s = emoji.replace(s)

        s = s.replace(Regex("Rp\\s?([\\d.]+)")) { m ->
            " ${IndonesianNumber.toWords(m.groupValues[1].replace(".", "").toLongOrNull() ?: 0)} rupiah "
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
        s = s.replace(Regex("\\bDll\\."), "dan lain lain")
        s = s.replace(Regex("\\bKg\\b"), "kilogram")
        s = s.replace(Regex("\\bKm\\b"), "kilometer")

        if (settings.readPunctuation) {
            s = s.replace(",", " koma ")
            s = s.replace(".", " titik ")
            s = s.replace("?", " tanda tanya ")
            s = s.replace("!", " tanda seru ")
        }

        return s.replace(Regex("\\s+"), " ").trim()
    }
}