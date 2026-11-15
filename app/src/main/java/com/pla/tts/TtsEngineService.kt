package com.pla.tts

import android.media.AudioFormat
import android.speech.tts.SynthesisCallback
import android.speech.tts.SynthesisRequest
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService
import java.nio.ByteBuffer
import java.nio.ByteOrder

class TtsEngineService : TextToSpeechService() {

    private var pipeline: SpeakerPipeline? = null
    @Volatile private var stopFlag = false

    override fun onCreate() {
        super.onCreate()
        // KOSONGKAN DULU. Jangan load mesin AI saat aplikasi baru dipindai Android.
    }

    private fun getPipeline(): SpeakerPipeline {
        if (pipeline == null) {
            pipeline = SpeakerPipeline(this)
        }
        return pipeline!!
    }

    // KEMBALIKAN DEKLARASI BAHASA INDONESIA & INGGRIS
    override fun onIsLanguageAvailable(l: String?, c: String?, v: String?): Int {
        val lang = l?.lowercase() ?: return TextToSpeech.LANG_NOT_SUPPORTED
        return if (lang == "id" || lang == "ind" || lang == "en" || lang == "eng") {
            TextToSpeech.LANG_AVAILABLE
        } else {
            TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    override fun onGetLanguage(): Array<String> {
        return arrayOf("ind", "IDN", "")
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

            // Panggil AI di dalam blok try-catch yang aman
            val pcmShort = try {
                getPipeline().synthesize(request.text ?: "")
            } catch (e: Throwable) {
                // JIKA AI GAGAL (misal model tidak cocok), KELUARKAN BUNYI BIP
                ShortArray(22050) { 5000 } 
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