package com.pla.tts

/**
 * Konfigurasi voice + URL kandidat.
 * Model disimpan di filesDir/voices/ (bukan assets) — diunduh di dalam app.
 *
 * Kalau semua URL kandidat gagal, layar download punya kolom "URL kustom"
 * supaya user bisa tempel URL dari HuggingFace langsung.
 */
data class VoiceConfig(
    val name: String,
    val modelFileName: String,
    val configFileName: String,
    val sampleRate: Int = 22050
) {
    companion object {
        val DEFAULT = VoiceConfig(
            name = "id_ID",
            modelFileName = "id_ID-medium.onnx",
            configFileName = "id_ID-medium.onnx.json"
        )

        /**
         * Kandidat URL, dicoba berurutan. Kalau satu 404, coba berikutnya.
         * Update di sini kalau ada voice Piper Indonesia yang lebih baru.
         * Cek: https://huggingface.co/rhasspy/piper-voices
         */
        val MODEL_URL_CANDIDATES = listOf(
            "https://huggingface.co/rhasspy/piper-voices/resolve/main/id/id_ID/medium/id_ID-medium.onnx",
            "https://huggingface.co/rhasspy/piper-voices/resolve/main/id/id_ID/id_ID-medium.onnx",
            "https://huggingface.co/rhasspy/piper-voices/resolve/main/id/id_ID/x_low/id_ID-x_low.onnx"
        )

        /** Konfigurasi JSON mengikuti file model: tambahkan ".json" di belakang. */
        fun configUrlFor(modelUrl: String): String = "$modelUrl.json"

        fun modelUrlDerivedConfigUrl(modelUrl: String): String = "$modelUrl.json"
    }
}