package com.pla.tts

data class VoiceEntry(
    val id: String,
    val displayName: String,
    val language: String,
    val langCode: String,
    val quality: String,
    val gender: String,
    val sizeMb: Int,
    val description: String,
    val hfRepo: String,
    val modelFileName: String,
    val configFileName: String,
    val sampleRate: Int = 22050
) {
    val modelUrl: String get() = "https://huggingface.co/$hfRepo/resolve/main/$modelFileName"
    val configUrl: String get() = "https://huggingface.co/$hfRepo/resolve/main/$configFileName"
    val tokensUrl: String get() = "https://huggingface.co/$hfRepo/resolve/main/tokens.txt"
}

object VoiceCatalog {
    val ESPEAK_DATA_URL = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/espeak-ng-data.zip"

    val voices: List<VoiceEntry> = listOf(
        VoiceEntry(
            id = "id_ID-news_tts-medium",
            displayName = "Indonesia — News Anchor",
            language = "Bahasa Indonesia",
            langCode = "ind",
            quality = "Medium (22kHz)",
            gender = "Netral",
            sizeMb = 60,
            description = "Suara pembaca berita bahasa Indonesia. Natural, jelas, cocok untuk navigasi, pembaca layar, dan konten.",
            hfRepo = "csukuangfj/vits-piper-id_ID-news_tts-medium",
            modelFileName = "id_ID-news_tts-medium.onnx",
            configFileName = "id_ID-news_tts-medium.onnx.json"
        ),
        VoiceEntry(
            id = "en_US-lessac-high",
            displayName = "English US — Lessac High",
            language = "English (US)",
            langCode = "eng",
            quality = "High (22kHz)",
            gender = "Female",
            sizeMb = 110,
            description = "High-quality American English female voice. Very natural prosody.",
            hfRepo = "csukuangfj/vits-piper-en_US-lessac-high",
            modelFileName = "en_US-lessac-high.onnx",
            configFileName = "en_US-lessac-high.onnx.json"
        ),
        VoiceEntry(
            id = "en_US-amy-low",
            displayName = "English US — Amy Low",
            language = "English (US)",
            langCode = "eng",
            quality = "Low (16kHz)",
            gender = "Female",
            sizeMb = 63,
            description = "Lightweight American English female. Fast synthesis, good for older devices.",
            hfRepo = "csukuangfj/vits-piper-en_US-amy-low",
            modelFileName = "en_US-amy-low.onnx",
            configFileName = "en_US-amy-low.onnx.json",
            sampleRate = 16000
        ),
        VoiceEntry(
            id = "en_GB-alan-medium",
            displayName = "English UK — Alan Medium",
            language = "English (UK)",
            langCode = "eng",
            quality = "Medium (22kHz)",
            gender = "Male",
            sizeMb = 63,
            description = "British English male voice. Clear and authoritative.",
            hfRepo = "csukuangfj/vits-piper-en_GB-alan-medium",
            modelFileName = "en_GB-alan-medium.onnx",
            configFileName = "en_GB-alan-medium.onnx.json"
        )
    )

    fun findById(id: String): VoiceEntry? = voices.find { it.id == id }
}