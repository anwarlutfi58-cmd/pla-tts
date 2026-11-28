package com.pla.tts

import android.content.Context

class SpeakerPipeline(ctx: Context) {
    private val settings = PlaSettings(ctx)
    private val normalizer = TextNormalizer(EmojiReader(ctx), settings)
    private val synth: Synthesizer = PiperSynthesizer(ctx)

    fun synthesize(text: String): ShortArray {
        val normalized = normalizer.normalize(text)
        if (normalized.isBlank()) return ShortArray(0)
        val sentences = splitSentences(normalized)
        var totalSize = 0; val chunks = ArrayList<ShortArray>()
        for (s in sentences) {
            val tokens = s.split(' ').filter { it.isNotBlank() }
            if (tokens.isEmpty()) continue
            val pcm = synth.synthesize(tokens)
            if (pcm.isNotEmpty()) { chunks.add(pcm); totalSize += pcm.size }
        }
        if (chunks.isEmpty()) return ShortArray(0)
        val result = ShortArray(totalSize); var off = 0
        for (c in chunks) { System.arraycopy(c, 0, result, off, c.size); off += c.size }
        return result
    }

    private fun splitSentences(t: String): List<String> {
        val r = mutableListOf<String>(); val sb = StringBuilder()
        for (c in t) { sb.append(c); if (c in ".!?\n") { val s = sb.toString().trim(); if (s.isNotEmpty()) r.add(s); sb.clear() } }
        val rem = sb.toString().trim(); if (rem.isNotEmpty()) r.add(rem)
        return r.ifEmpty { listOf(t) }
    }
}

interface Synthesizer { fun synthesize(tokens: List<String>): ShortArray }