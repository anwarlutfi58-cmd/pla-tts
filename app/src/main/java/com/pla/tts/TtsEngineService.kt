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
    private fun getPipeline(): SpeakerPipeline { if (pipeline == null) pipeline = SpeakerPipeline(this); return pipeline!! }
    override fun onCreate() { super.onCreate() }
    override fun onIsLanguageAvailable(l: String?, c: String?, v: String?): Int { val lang = l?.lowercase() ?: ""; return when { lang == "ind" || lang == "id" || lang == "in" -> TextToSpeech.LANG_COUNTRY_AVAILABLE; lang == "eng" || lang == "en" -> TextToSpeech.LANG_AVAILABLE; else -> TextToSpeech.LANG_NOT_SUPPORTED } }
    override fun onGetLanguage(): Array<String> = arrayOf("ind", "IDN", "")
    override fun onLoadLanguage(l: String?, c: String?, v: String?): Int = onIsLanguageAvailable(l, c, v)
    override fun onStop() { stopFlag = true }
    override fun onSynthesizeText(request: SynthesisRequest?, callback: SynthesisCallback?) {
        if (request == null || callback == null) return; stopFlag = false
        try { val sr = 22050; callback.start(sr, AudioFormat.ENCODING_PCM_16BIT, 1)
            val pcm = try { getPipeline().synthesize(request.text ?: "") } catch (e: Throwable) { Log.e("PLA_TTS", "Error: ${e.message}"); ShortArray(0) }
            val bytes = shortToByte(pcm); val maxBuf = callback.maxBufferSize; var off = 0
            while (off < bytes.size) { if (stopFlag) { callback.error(); return }; val n = minOf(maxBuf, bytes.size - off); callback.audioAvailable(bytes, off, n); off += n }
            callback.done()
        } catch (t: Throwable) { callback.error() }
    }
    private fun shortToByte(s: ShortArray): ByteArray { val b = ByteArray(s.size * 2); val buf = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN); for (v in s) buf.putShort(v); return b }
}