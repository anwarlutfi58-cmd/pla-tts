package com.pla.tts

import kotlin.math.cos

object AudioEffects {
    fun timeStretch(pcm: ShortArray, factor: Float): ShortArray {
        if (factor == 1.0f || pcm.isEmpty()) return pcm
        if (factor <= 0f) return pcm
        val winSize = 1024
        val hopIn = winSize / 2
        val hopOut = (hopIn * factor).toInt().coerceAtLeast(1)
        val outLen = (pcm.size * factor).toInt()
        if (outLen <= 0) return pcm
        val window = FloatArray(winSize) { i ->
            (0.5 * (1.0 - cos(2.0 * Math.PI * i / (winSize - 1)))).toFloat()
        }
        val acc = FloatArray(outLen)
        var inPos = 0
        var outPos = 0
        while (inPos + winSize <= pcm.size && outPos < outLen) {
            val limit = minOf(winSize, outLen - outPos, pcm.size - inPos)
            for (i in 0 until limit) acc[outPos + i] += pcm[inPos + i] * window[i]
            inPos += hopIn
            outPos += hopOut
        }
        return ShortArray(outLen) { acc[it].toInt().coerceIn(-32768, 32767).toShort() }
    }

    fun pitchShift(pcm: ShortArray, factor: Float): ShortArray {
        if (factor == 1.0f || pcm.isEmpty()) return pcm
        if (factor <= 0f) return pcm
        val resampled = resampleLinear(pcm, factor)
        return timeStretch(resampled, 1f / factor)
    }

    fun applyVolume(pcm: ShortArray, vol: Float): ShortArray {
        if (vol == 1.0f) return pcm
        val v = vol.coerceIn(0f, 3f)
        return ShortArray(pcm.size) { (pcm[it] * v).toInt().coerceIn(-32768, 32767).toShort() }
    }

    private fun resampleLinear(pcm: ShortArray, factor: Float): ShortArray {
        val newLen = (pcm.size / factor).toInt()
        if (newLen <= 0) return ShortArray(0)
        val out = ShortArray(newLen)
        val last = pcm.size - 1
        for (i in 0 until newLen) {
            val src = i * factor
            val lo = src.toInt().coerceIn(0, last)
            val hi = (lo + 1).coerceAtMost(last)
            val frac = src - lo
            val v = pcm[lo] * (1 - frac) + pcm[hi] * frac
            out[i] = v.toInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }
}