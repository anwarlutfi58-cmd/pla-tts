package com.pla.tts

enum class EngineType { PIPER, MMS }

data class VoiceEntry(
    val id: String, val displayName: String, val language: String,
    val langCode: String, val quality: String, val gender: String,
    val sizeMb: Int, val description: String, val license: String,
    val engine: EngineType, val modelUrl: String,
    val configUrl: String?, val tokensUrl: String?,
    val sampleRate: Int = 22050
)

object VoiceCatalog {
    val voices = listOf(
        VoiceEntry("piper-id-news", "🇮🇩 Indonesia — News Anchor", "Bahasa Indonesia", "ind",
            "Medium 22kHz", "Netral", 60, "Suara pembaca berita. Natural, jelas. Cocok untuk navigasi & pembaca layar.",
            "MIT ✅", EngineType.PIPER,
            "https://huggingface.co/rhasspy/piper-voices/resolve/main/id/id_ID/news_tts/medium/id_ID-news_tts-medium.onnx",
            "https://huggingface.co/rhasspy/piper-voices/resolve/main/id/id_ID/news_tts/medium/id_ID-news_tts-medium.onnx.json",
            null, 22050),
        VoiceEntry("mms-ind", "🇮🇩 Indonesia — MMS Female", "Bahasa Indonesia", "ind",
            "Standard 16kHz", "Female", 114, "Suara wanita dari Meta MMS. Alternatif selain Piper.",
            "CC-BY-NC ⚠️", EngineType.MMS,
            "https://huggingface.co/willwade/mms-tts-multilingual-models-onnx/resolve/main/ind/model.onnx",
            null,
            "https://huggingface.co/willwade/mms-tts-multilingual-models-onnx/resolve/main/ind/tokens.txt",
            16000),
        VoiceEntry("mms-jav", "🇮🇩 Jawa — MMS Javanese", "Basa Jawa", "jav",
            "Standard 16kHz", "Female", 114, "Suara bahasa Jawa dari Meta MMS. Satu-satunya model Jawa open-source.",
            "CC-BY-NC ⚠️", EngineType.MMS,
            "https://huggingface.co/willwade/mms-tts-multilingual-models-onnx/resolve/main/jav/model.onnx",
            null,
            "https://huggingface.co/willwade/mms-tts-multilingual-models-onnx/resolve/main/jav/tokens.txt",
            16000),
        VoiceEntry("mms-sun", "🇮🇩 Sunda — MMS Sundanese", "Basa Sunda", "sun",
            "Standard 16kHz", "Female", 114, "Suara bahasa Sunda dari Meta MMS. Satu-satunya model Sunda open-source.",
            "CC-BY-NC ⚠️", EngineType.MMS,
            "https://huggingface.co/willwade/mms-tts-multilingual-models-onnx/resolve/main/sun/model.onnx",
            null,
            "https://huggingface.co/willwade/mms-tts-multilingual-models-onnx/resolve/main/sun/tokens.txt",
            16000),
        VoiceEntry("piper-en-lessac", "🇺🇸 English US — Lessac High", "English (US)", "eng",
            "High 22kHz", "Female", 110, "High-quality American English female. Very natural prosody.",
            "MIT ✅", EngineType.PIPER,
            "https://huggingface.co/rhasspy/piper-voices/resolve/main/en/en_US/lessac/high/en_US-lessac-high.onnx",
            "https://huggingface.co/rhasspy/piper-voices/resolve/main/en/en_US/lessac/high/en_US-lessac-high.onnx.json",
            null, 22050),
        VoiceEntry("piper-en-amy", "🇺🇸 English US — Amy Low", "English (US)", "eng",
            "Low 16kHz", "Female", 63, "Lightweight American English female. Fast synthesis.",
            "MIT ✅", EngineType.PIPER,
            "https://huggingface.co/rhasspy/piper-voices/resolve/main/en/en_US/amy/low/en_US-amy-low.onnx",
            "https://huggingface.co/rhasspy/piper-voices/resolve/main/en/en_US/amy/low/en_US-amy-low.onnx.json",
            null, 16000),
        VoiceEntry("piper-en-alan", "🇬🇧 English UK — Alan Medium", "English (UK)", "eng",
            "Medium 22kHz", "Male", 63, "British English male voice. Clear and authoritative.",
            "MIT ✅", EngineType.PIPER,
            "https://huggingface.co/rhasspy/piper-voices/resolve/main/en/en_GB/alan/medium/en_GB-alan-medium.onnx",
            "https://huggingface.co/rhasspy/piper-voices/resolve/main/en/en_GB/alan/medium/en_GB-alan-medium.onnx.json",
            null, 22050)
    )
    fun findById(id: String) = voices.find { it.id == id }
}