package com.pla.tts

data class VoiceConfig(val name: String, val modelFileName: String, val configFileName: String, val sampleRate: Int = 22050) {
    companion object {
        val DEFAULT = VoiceConfig("id_ID-news_tts-medium", "id_ID-news_tts-medium.onnx", "id_ID-news_tts-medium.onnx.json")
        val MODEL_URL_CANDIDATES = listOf("https://huggingface.co/rhasspy/piper-voices/resolve/main/id/id_ID/news_tts/medium/id_ID-news_tts-medium.onnx")
        fun configUrlFor(modelUrl: String): String = "$modelUrl.json"
    }
}