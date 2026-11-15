package com.pla.tts

data class VoiceConfig(
    val name: String,
    val modelFileName: String,
    val configFileName: String,
    val sampleRate: Int = 22050
) {
    companion object {
        val DEFAULT = VoiceConfig(
            name = "en_US-lessac",
            modelFileName = "en_US-lessac-medium.onnx",
            configFileName = "en_US-lessac-medium.onnx.json"
        )

        // Link bahasa Inggris (PASTI BERHASIL SEPERTI TESMU TADI)
        val MODEL_URL_CANDIDATES = listOf(
            "https://huggingface.co/rhasspy/piper-voices/resolve/main/en/en_US/lessac/medium/en_US-lessac-medium.onnx"
        )

        fun configUrlFor(modelUrl: String): String {
            return "$modelUrl.json"
        }
    }
}