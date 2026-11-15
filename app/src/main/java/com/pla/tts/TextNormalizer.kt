package com.platts

class TextNormalizer(
    private val emoji: EmojiReader,
    private val settings: PlaSettings
) {
    fun normalize(input: String): String {
        var s = input

        // 1. Emoji (opsional)
        if (settings.readEmoji) s = emoji.replace(s)

        // 2. Angka + mata uang
        s = s.replace(Regex("Rp\\s?([\\d.]+)")) { m ->
            " ${numberToWords(m.groupValues[1].replace(".", ""))} rupiah "
        }
        s = s.replace(Regex("\\b\\d{1,3}(\\.\\d{3})+(,\\d+)?\\b")) { m ->
            numberToWords(m.value.replace(".", "").replace(",", "."))
        }
        s = s.replace(Regex("\\b\\d+\\b")) { m -> numberToWords(m.value) }

        // 3. Singkatan umum
        s = s.replace(Regex("\\bJl\\."), "Jalan")
        s = s.replace(Regex("\\bDr\\."), "Dokter")
        s = s.replace(Regex("\\bDsb\\."), "dan sebagainya")
        s = s.replace(Regex("\\bDll\\."), "dan lain lain")
        s = s.replace(Regex("\\bSd\\."), "sampai dengan")
        s = s.replace(Regex("\\bKg\\b"), "kilogram")
        s = s.replace(Regex("\\bKm\\b"), "kilometer")

        // 4. Tanda baca dibaca (opsional)
        if (settings.readPunctuation) {
            s = s.replace(",", " koma ")
            s = s.replace(".", " titik ")
            s = s.replace("?", " tanda tanya ")
            s = s.replace("!", " tanda seru ")
        }

        // 5. Rapikan spasi
        return s.replace(Regex("\\s+"), " ").trim()
    }

    private fun numberToWords(n: String): String {
        val v = n.toLongOrNull() ?: return n
        return IndonesianNumber.toWords(v)
    }
}