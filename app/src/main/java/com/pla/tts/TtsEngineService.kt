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
    private lateinit var engine: TtsEngine; private lateinit var vm: VoiceManager; private lateinit var settings: PlaSettings
    @Volatile private var stopFlag = false

    override fun onCreate() { super.onCreate(); vm = VoiceManager(this); settings = PlaSettings(this); engine = TtsEngine(this) }
    override fun onIsLanguageAvailable(l: String?, c: String?, v: String?): Int { val lang = l?.lowercase() ?: ""; return when { lang=="ind"||lang=="id"||lang=="in"||lang=="jav"||lang=="jv"||lang=="sun"||lang=="su" -> TextToSpeech.LANG_COUNTRY_AVAILABLE; lang=="eng"||lang=="en" -> TextToSpeech.LANG_AVAILABLE; else -> TextToSpeech.LANG_NOT_SUPPORTED } }
    override fun onGetLanguage(): Array<String> = arrayOf("ind", "IDN", "")
    override fun onLoadLanguage(l: String?, c: String?, v: String?): Int { val id = settings.activeVoiceId; if (id.isNotEmpty() && vm.isInstalled(id)) engine.load(id); return onIsLanguageAvailable(l, c, v) }
    override fun onStop() { stopFlag = true }

    override fun onSynthesizeText(request: SynthesisRequest?, callback: SynthesisCallback?) {
        if (request == null || callback == null) return; stopFlag = false
        val id = settings.activeVoiceId; if (id.isEmpty() || !vm.isInstalled(id)) { callback.error(); return }
        if (!engine.isLoaded() && !engine.load(id)) { callback.error(); return }
        val sr = engine.sampleRate(); val maxBuf = callback.maxBufferSize
        callback.start(sr, AudioFormat.ENCODING_PCM_16BIT, 1)
        try { val pcm = engine.synthesize(request.text ?: ""); val bytes = shortToByte(pcm); var off = 0; while (off < bytes.size) { if (stopFlag) { callback.error(); return }; val n = minOf(maxBuf, bytes.size - off); callback.audioAvailable(bytes, off, n); off += n }; callback.done() }
        catch (t: Throwable) { Log.e("PLA_TTS", "Error: ${t.message}"); callback.error() }
    }

    private fun shortToByte(s: ShortArray): ByteArray { val b = ByteArray(s.size * 2); val buf = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN); for (v in s) buf.putShort(v); return b }
    override fun onDestroy() { engine.unload(); super.onDestroy() }
}