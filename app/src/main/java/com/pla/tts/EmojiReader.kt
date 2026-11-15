package com.platts

import android.content.Context

/**
 * Mengubah emoji menjadi deskripsi bahasa Indonesia.
 * Mapping disimpan di assets/emoji_map.tsv (format: emoji<TAB>deskripsi),
 * mudah diperluas tanpa ubah kode.
 *
 * Contoh isi emoji_map.tsv:
 *   😀    wajah tersenyum lebar
 *   😂    wajah tertawa terbahak
 *   👍    jempol ke atas
 *   ❤️    hati merah
 *   🔥    api
 *   😭    wajah menangis
 *   ...
 */
class EmojiReader(ctx: Context) {
    private val map: Map<String, String> = runCatching {
        ctx.assets.open("emoji_map.tsv").bufferedReader().useLines { lines ->
            lines.mapNotNull { line ->
                val parts = line.split('\t')
                if (parts.size >= 2) parts[0].trim() to parts[1].trim() else null
            }.toMap()
        }
    }.getOrDefault(emptyMap())

    /** Ganti setiap emoji dengan " <deskripsi> ". */
    fun replace(text: String): String {
        if (map.isEmpty()) return text
        var s = text
        // urutkan dari yang terpanjang dulu supaya emoji multi-codepoint (❤️, 👨‍👩‍👧) match duluan
        val keys = map.keys.sortedByDescending { it.length }
        for (k in keys) {
            if (s.contains(k)) s = s.replace(k, " ${map[k]} ")
        }
        return s
    }
}