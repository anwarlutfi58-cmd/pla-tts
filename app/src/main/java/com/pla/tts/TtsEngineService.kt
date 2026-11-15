package com.pla.tts

import android.media.AudioFormat
import android.speech.tts.SynthesisCallback
import android.speech.tts.SynthesisRequest
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService

class TtsEngineService : TextToSpeechService() {

    override fun onIsLanguageAvailable(lang: String?, country: String?, variant: String?): Int {
        return TextToSpeech.LANG_AVAILABLE
    }

    override fun onGetLanguage(): Array<String> {
        return arrayOf("ind", "IDN", "")
    }

    override fun onLoadLanguage(lang: String?, country: String?, variant: String?): Int {
        return TextToSpeech.LANG_AVAILABLE
    }

    override fun onStop() {
        // Kosong
    }

    override fun onSynthesizeText(request: SynthesisRequest?, callback: SynthesisCallback?) {
        if (callback == null) return
        try {
            callback.start(16000, AudioFormat.ENCODING_PCM_16BIT, 1)
            // Mengirim audio kosong (diam) 0.5 detik
            val dummyAudio = ByteArray(16000) 
            callback.audioAvailable(dummyAudio, 0, dummyAudio.size)
            callback.done()
        } catch (e: Exception) {
            callback.error()
        }
    }
}