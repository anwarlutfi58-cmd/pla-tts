package com.pla.tts

import android.media.AudioFormat
import android.speech.tts.SynthesisCallback
import android.speech.tts.SynthesisRequest
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService

class TtsEngineService : TextToSpeechService() {

    override fun onIsLanguageAvailable(l: String?, c: String?, v: String?): Int {
        return TextToSpeech.LANG_AVAILABLE
    }

    override fun onGetLanguage(): Array<String> {
        return arrayOf("ind", "IDN", "")
    }

    override fun onLoadLanguage(l: String?, c: String?, v: String?): Int {
        return TextToSpeech.LANG_AVAILABLE
    }

    override fun onStop() {
        // Kosong
    }

    override fun onSynthesizeText(request: SynthesisRequest?, callback: SynthesisCallback?) {
        if (callback == null) return
        try {
            val sampleRate = 16000
            callback.start(sampleRate, AudioFormat.ENCODING_PCM_16BIT, 1)
            
            // Hanya mengeluarkan suara DIAM selama 1 detik (tidak mungkin crash)
            val buffer = ByteArray(sampleRate * 2) 
            callback.audioAvailable(buffer, 0, buffer.size)
            callback.done()
        } catch (e: Exception) {
            callback.error()
        }
    }
}