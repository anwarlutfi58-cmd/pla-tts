package com.pla.tts

import android.media.AudioFormat
import android.speech.tts.SynthesisCallback
import android.speech.tts.SynthesisRequest
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService
import java.nio.ByteBuffer
import java.nio.ByteOrder

class TtsEngineService : TextToSpeechService() {

    private lateinit var pipeline: SpeakerPipeline
    @Volatile private var stopFlag = false

    override fun onCreate() {
        super.onCreate()
        pipeline = SpeakerPipeline(this)
    }

    // MENGEMBALIKAN BAHASA INGGRIS AGAR MUNCUL DI DAFTAR
    override fun onIsLanguageAvailable(l: String?, c: String?, v: String?): Int {
        val lang = l?.lowercase() ?: return TextToSpeech.LANG_NOT_SUPPORTED
        return if (lang == "en" || lang == "eng") TextToSpeech.LANG_AVAILABLE
        else TextToSpeech.LANG_NOT_SUPPORTED
    }

    override fun onGetLanguage(): Array<String> {
        return arrayOf("eng", "USA", "")
    }

    override fun onLoadLanguage(l: String?, c: String?, v: String?): Int = onIsLanguageAvailable(l, c, v)

    override fun onStop() { 
        stopFlag = true 
    }

    override fun onSynthesizeText(request: SynthesisRequest?, callback: SynthesisCallback?) {
        if (request == null || callback == null) return
        
        stopFlag = false
        try {
            val sampleRate = 22050 
            callback.start(sampleRate, AudioFormat.ENCODING_PCM_16BIT, 1)

            // Panggil AI. Jika AI crash, tangkap error-nya.
            val pcmShort = try {
                pipeline.synthesize(request.text ?: "")
            } catch (e: Exception) {
                // Jika AI gagal, buat suara beep panjang sebagai pertanda (agar tidak diam total)
                val beep = ShortArray(22050) { 5000 } 
                beep
            }

            val pcmBytes = shortArrayToByteArray(pcmShort)

            val chunk = sampleRate * 200 / 1000 * 2
            var offset = 0
            while (offset < pcmBytes.size) {
                if (stopFlag) { 
                    callback.error()
                    return 
                }
                val n = minOf(chunk, pcmBytes.size - offset)
                callback.audioAvailable(pcmBytes, offset, n)
                offset += n
            }

            callback.done()
        } catch (t: Throwable) {
            callback.error()
        }
    }

    private fun shortArrayToByteArray(shorts: ShortArray): ByteArray {
        val bytes = ByteArray(shorts.size * 2)
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        for (s in shorts) buffer.putShort(s)
        return bytes
    }
}