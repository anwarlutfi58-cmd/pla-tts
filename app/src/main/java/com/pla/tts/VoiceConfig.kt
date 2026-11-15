package com.pla.tts

data class VoiceConfig(
    val name: String,
    val modelFileName: String,
    val configFileName: String,
    val sampleRate: Int = 16000
) {
    companion object {
        val DEFAULT = VoiceConfig(
            name = "indonesian-mms",
            modelFileName = "model.onnx",
            configFileName = "tokens.txt"
        )

        // Link model MMS-TTS Indonesia (PASTI ADA)
        val MODEL_URL_CANDIDATES = listOf(
            "https://huggingface.co/csukuangfj/vits-mms-ind/resolve/main/model.onnx"
        )

        fun configUrlFor(modelUrl: String): String {
            return "https://huggingface.co/csukuangfj/vits-mms-ind/resolve/main/tokens.txt"
        }
    }
}