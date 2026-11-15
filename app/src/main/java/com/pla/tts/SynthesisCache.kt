package com.platts

/** Cache hasil sintesis untuk teks berulang (TikTok banyak "Suka", "Komentar", dll). */
class SynthesisCache(maxEntries: Int = 96) {

    private val map = object : LinkedHashMap<String, ShortArray>(maxEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ShortArray>?): Boolean =
            size > maxEntries
    }

    @Synchronized fun get(key: String): ShortArray? = map[key]

    @Synchronized fun put(key: String, pcm: ShortArray) {
        if (pcm.size < 22050 * 3) map[key] = pcm   // cache hanya yang < ~3 detik
    }

    @Synchronized fun clear() = map.clear()
}