package com.platts

data class ProsodySegment(
    val tokens: List<String>,
    val rate: Float,
    val pitch: Float,
    val volume: Float,
    val pauseAfterMs: Int,
    val risingIntonation: Boolean
)

class ProsodyEngine {

    fun buildSegments(tokens: List<String>, style: String): List<ProsodySegment> {
        val preset = stylePreset(style)
        val segments = mutableListOf<ProsodySegment>()
        var buffer = mutableListOf<String>()

        for (tok in tokens) {
            buffer.add(tok)
            val end = tok in setOf(".", "!", "?")
            val soft = tok in setOf(",", ";", ":")
            if (end || soft) {
                segments.add(
                    ProsodySegment(
                        tokens = buffer.toList(),
                        rate = preset.rate,
                        pitch = preset.pitch,
                        volume = preset.volume,
                        pauseAfterMs = when (tok) {
                            "," -> 150; ";", ":" -> 200
                            "." -> 400; "?", "!" -> 350
                            else -> 0
                        },
                        risingIntonation = tok == "?"
                    )
                )
                buffer = mutableListOf()
            }
        }
        if (buffer.isNotEmpty())
            segments.add(ProsodySegment(buffer, preset.rate, preset.pitch, preset.volume, 0, false))
        return segments
    }

    fun applyShaping(pcm: ShortArray, seg: ProsodySegment, settings: PlaSettings): ShortArray {
        val vol = (seg.volume * settings.volume).coerceIn(0f, 2f)
        // TODO minggu 3: Sonic untuk rate & pitch
        return if (vol != 1.0f)
            ShortArray(pcm.size) { (pcm[it] * vol).toInt().coerceIn(-32768, 32767).toShort() }
        else pcm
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