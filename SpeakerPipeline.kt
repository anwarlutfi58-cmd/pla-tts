package com.platts

import android.content.Context

class SpeakerPipeline(ctx: Context) {

    private val settings = PlaSettings(ctx)
    private val emoji = EmojiReader(ctx)
    private val normalizer = TextNormalizer(emoji, settings)
    private val g2p = IndonesianG2P()
    private val prosody = ProsodyEngine()
    private val cache = SynthesisCache()
    private val synth: Synthesizer = DummyToneSynthesizer()  // minggu 2: Piper

    fun synthesize(text: String): ShortArray {
        val normalized = normalizer.normalize(text)
        val cacheKey = "$normalized|${settings.style}|${settings.speed}|${settings.pitch}"

        if (settings.useCache) {
            cache.get(cacheKey)?.let { return it }
        }

        val tokens = g2p.convert(normalized)
        val segments = prosody.buildSegments(tokens, settings.style)

        val out = ArrayList<Short>()
        for (seg in segments) {
            val pcm = synth.synthesize(seg.tokens)
            val shaped = prosody.applyShaping(pcm, seg, settings)
            out.addAll(shaped.toList())
            if (seg.pauseAfterMs > 0) out.addAll(silence(seg.pauseAfterMs))
        }

        val result = out.toShortArray()
        if (settings.useCache) cache.put(cacheKey, result)
        return result
    }

    private fun silence(ms: Int): ShortArray = ShortArray(22050 * ms / 1000)
}

interface Synthesizer {
    fun synthesize(tokens: List<String>): ShortArray
}