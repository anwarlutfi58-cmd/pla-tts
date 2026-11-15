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
        // Menyalakan mesin AI (ONNX)
        pipeline = SpeakerPipeline(this)
    }

    override fun onIsLanguageAvailable(l: String?, c: String?, v: String?): Int {
        return TextToSpeech.LANG_AVAILABLE
    }

    override fun onGetLanguage(): Array<String> {
        return arrayOf("eng", "USA", "") // Sementara set ke English dulu karena model yang terunduh adalah lessac (Inggris)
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
            val sampleRate = 22050 // Standar Piper
            callback.start(sampleRate, AudioFormat.ENCODING_PCM_16BIT, 1)

            // Mengubah teks menjadi suara menggunakan AI
            val pcmShort = pipeline.synthesize(request.text ?: "")
            val pcmBytes = shortArrayToByteArray(pcmShort)

            val chunk = sampleRate * 200 / 1000 * 2 // Kirim per 200ms agar tidak delay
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