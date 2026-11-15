package com.pla.tts

import android.media.AudioFormat
import android.speech.tts.SynthesisCallback
import android.speech.tts.SynthesisRequest
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder

class TtsEngineService : TextToSpeechService() {

    private var pipeline: SpeakerPipeline? = null
    @Volatile private var stopFlag = false

    private fun getPipeline(): SpeakerPipeline {
        if (pipeline == null) {
            pipeline = SpeakerPipeline(this)
        }
        return pipeline!!
    }

    override fun onCreate() {
        super.onCreate()
        // Sengaja dikosongkan agar Android tidak crash saat memuat aplikasi
    }

    // MEMAKSA ANDROID MENAMPILKAN SEMUA BAHASA
    override fun onIsLanguageAvailable(l: String?, c: String?, v: String?): Int {
        return TextToSpeech.LANG_AVAILABLE
    }

    override fun onGetLanguage(): Array<String> {
        return arrayOf("eng", "USA", "")
    }

    override fun onLoadLanguage(l: String?, c: String?, v: String?): Int {
        return TextToSpeech.LANG_AVAILABLE
    }

    override fun onStop() { 
        stopFlag = true 
    }

    override fun onSynthesizeText(request: SynthesisRequest?, callback: SynthesisCallback?) {
        if (request == null || callback == null) return
        
        stopFlag = false
        try {
            val sampleRate = 22050 
            callback.start(sampleRate, AudioFormat.ENCODING_PCM_16BIT, 1)

            // Memanggil mesin AI
            val pcmShort = try {
                getPipeline().synthesize(request.text ?: "")
            } catch (e: Throwable) {
                Log.e("PLA_TTS", "AI Error: ${e.message}")
                ShortArray(0)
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