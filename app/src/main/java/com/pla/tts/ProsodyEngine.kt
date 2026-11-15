package com.pla.tts

data class ProsodySegment(
    val tokens: List<String>,
    val rate: Float,
    val pitch: Float,
    val volume: Float,
    val pauseAfterMs: Int,
    val risingIntonation: Boolean
)

class ProsodyEngine {

    fun buildSegments(text: String, style: String): List<ProsodySegment> {
        val preset = stylePreset(style)
        val segments = mutableListOf<ProsodySegment>()
        val buffer = StringBuilder()

        val tokens = text.split(' ')
            .filter { it.isNotBlank() }

        for (tok in tokens) {
            buffer.append(tok).append(' ')
            val lastChar = tok.lastOrNull()
            val isEnd = lastChar == '.' || lastChar == '!' || lastChar == '?'
            val isSoft = lastChar == ',' || lastChar == ';' || lastChar == ':'

            if (isEnd || isSoft) {
                segments.add(
                    ProsodySegment(
                        tokens = buffer.toString().trim().split(' '),
                        rate = preset.rate,
                        pitch = preset.pitch,
                        volume = preset.volume,
                        pauseAfterMs = when (lastChar) {
                            ',' -> 150; ';', ':' -> 200
                            '.' -> 400; '?', '!' -> 350
                            else -> 0
                        },
                        risingIntonation = lastChar == '?'
                    )
                )
                buffer.clear()
            }
        }
        if (buffer.isNotEmpty()) {
            segments.add(
                ProsodySegment(
                    buffer.toString().trim().split(' '),
                    preset.rate, preset.pitch, preset.volume, 0, false
                )
            )
        }
        return segments
    }

    fun applyShaping(pcm: ShortArray, seg: ProsodySegment, settings: PlaSettings): ShortArray {
        val rate = (seg.rate * settings.speed).coerceIn(0.5f, 2.0f)
        val pitch = (seg.pitch * settings.pitch).coerceIn(0.5f, 2.0f)
        val vol = (seg.volume * settings.volume).coerceIn(0f, 2f)

        var out = pcm
        if (rate != 1.0f) out = AudioEffects.timeStretch(out, rate)
        if (pitch != 1.0f) out = AudioEffects.pitchShift(out, pitch)
        if (vol != 1.0f) out = AudioEffects.applyVolume(out, vol)
        return out
    }

    private data class Preset(val rate: Float, val pitch: Float, val volume: Float)

    private fun stylePreset(style: String) = when (style) {
        "ceria"  -> Preset(1.12f, 1.06f, 1.05f)
        "serius" -> Preset(0.90f, 0.95f, 1.00f)
        "tegas"  -> Preset(1.00f, 0.97f, 1.12f)
        "lembut" -> Preset(0.92f, 1.02f, 0.95f)
        else     -> Preset(1.00f, 1.00f, 1.00f)
    }
}