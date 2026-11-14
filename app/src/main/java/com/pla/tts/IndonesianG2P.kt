package com.pla.tts

/**
 * Grapheme-to-Phoneme sederhana untuk bahasa Indonesia.
 *
 * Bahasa Indonesia hampir 100% fonetis — huruf dibaca sesuai tulisannya.
 * Untuk minggu 1, kita hanya perlu:
 *   - memisahkan tanda baca jadi token sendiri
 *   - memecah teks jadi kata per kata
 *
 * Minggu 2 (integrasi Piper) akan menambahkan mapping ke vocab model:
 *   "ng" → ŋ, "ny" → ɲ, "sy" → ʃ, "kh" → x, dsb.
 */
class IndonesianG2P {

    fun convert(text: String): List<String> {
        // Pisahkan tanda baca agar jadi token sendiri (dipakai ProsodyEngine)
        val separated = text
            .replace(Regex("([.,!?;:])"), " $1 ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (separated.isEmpty()) return emptyList()

        return separated
            .split(' ')
            .filter { it.isNotBlank() }
    }
}