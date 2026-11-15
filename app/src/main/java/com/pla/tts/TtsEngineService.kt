package com.pla.tts

import android.media.AudioFormat
import android.speech.tts.SynthesisCallback
import android.speech.tts.SynthesisRequest
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService

class TtsEngineService : TextToSpeechService() {

    private lateinit var pipeline: SpeakerPipeline
    @Volatile private var stopFlag = false

    override fun onCreate() {
        super.onCreate()
        pipeline = SpeakerPipeline(this)
    }

    override fun onIsLanguageAvailable(l: String?, c: String?, v: String?): Int {
        val lang = l?.lowercase() ?: return TextToSpeech.LANG_NOT_SUPPORTED
        return if (lang == "id" || lang == "ind") TextToSpeech.LANG_AVAILABLE
        else TextToSpeech.LANG_NOT_SUPPORTED
    }

    override fun onGetLanguage(): Array<String> {
        return arrayOf("ind", "IDN", "")
    }

    override fun onLoadLanguage(l: String?, c: String?, v: String?): Int =
        onIsLanguageAvailable(l, c, v)

    override fun onStop() { 
        stopFlag = true 
    }

    override fun onSynthesizeText(request: SynthesisRequest?, callback: SynthesisCallback?) {
        if (request == null || callback == null) return
        
        stopFlag = false
        try {
            val sampleRate = 22050
            callback.start(sampleRate, AudioFormat.ENCODING_PCM_16BIT, 1)

            val pcm = pipeline.synthesize(request.text ?: "")

            val chunk = sampleRate * 200 / 1000
            var offset = 0
            while (offset < pcm.size) {
                if (stopFlag) { 
                    callback.error()
                    return 
                }
                val n = minOf(chunk, pcm.size - offset)
                callback.audioAvailable(pcm, offset, n)
                offset += n
            }

            callback.done()
        } catch (t: Throwable) {
            callback.error()
        }
    }
}