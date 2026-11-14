package com.pla.tts

import android.content.Context

class SpeakerPipeline(ctx: Context) {

    private val settings = PlaSettings(ctx)
    private val emoji = EmojiReader(ctx)
    private val normalizer = TextNormalizer(emoji, settings)
    private val prosody = ProsodyEngine()
    private val cache = SynthesisCache()
    private val synth: Synthesizer = PiperSynthesizer(ctx)

    fun synthesize(text: String): ShortArray {
        val normalized = normalizer.normalize(text)
        val cacheKey = "$normalized|${settings.style}|${settings.speed}|${settings.pitch}|${settings.volume}"
        if (settings.useCache) cache.get(cacheKey)?.let { return it }

        val segments = prosody.buildSegments(normalized, settings.style)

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