package com.pla.tts

import android.media.AudioFormat
import android.os.Handler
import android.os.Looper
import android.speech.tts.SynthesisCallback
import android.speech.tts.SynthesisRequest
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder

class TtsEngineService : TextToSpeechService() {
    private var engine: TtsEngine? = null
    private var vm: VoiceManager? = null
    private var settings: PlaSettings? = null
    @Volatile private var stopFlag = false

    override fun onCreate() {
        super.onCreate()
        try {
            vm = VoiceManager(this); settings = PlaSettings(this); engine = TtsEngine(this)
            val id = settings?.activeVoiceId ?: ""
            if (id.isNotEmpty() && vm?.isInstalled(id) == true) {
                Thread { try { engine?.load(id); engine?.synthesize(" "); Log.i("PLA_TTS", "pre-warm done") } catch (e: Throwable) { Log.e("PLA_TTS", "pre-warm fail: ${e.message}") } }.start()
            }
        } catch (e: Throwable) { Log.e("PLA_TTS", "onCreate fail: ${e.message}") }
    }

    override fun onIsLanguageAvailable(l: String?, c: String?, v: String?): Int = TextToSpeech.LANG_AVAILABLE

    override fun onGetLanguage(): Array<String> = arrayOf("ind", "IDN", "")

    override fun onLoadLanguage(l: String?, c: String?, v: String?): Int {
        try {
            val id = settings?.activeVoiceId ?: ""
            if (id.isNotEmpty() && vm?.isInstalled(id) == true && engine?.isLoaded() != true) engine?.load(id)
        } catch (_: Throwable) {}
        return TextToSpeech.LANG_AVAILABLE
    }

    override fun onStop() { stopFlag = true }

    override fun onSynthesizeText(request: SynthesisRequest?, callback: SynthesisCallback?) {
        if (request == null || callback == null) return
        stopFlag = false
        try {
            val id = settings?.activeVoiceId ?: ""
            if (id.isEmpty() || vm?.isInstalled(id) != true) { callback.error(); return }
            val eng = engine ?: run { callback.error(); return }
            if (!eng.isLoaded()) eng.load(id)
            if (!eng.isLoaded()) { callback.error(); return }
            val sr = eng.sampleRate(); val maxBuf = callback.maxBufferSize
            callback.start(sr, AudioFormat.ENCODING_PCM_16BIT, 1)
            val pcm = eng.synthesize(request.text ?: "")
            if (pcm.isEmpty()) { callback.done(); return }
            val bytes = shortToByte(pcm); var off = 0
            while (off < bytes.size) { if (stopFlag) { callback.error(); return }; val n = minOf(maxBuf, bytes.size - off); callback.audioAvailable(bytes, off, n); off += n }
            callback.done()
        } catch (t: Throwable) { Log.e("PLA_TTS", "synth error: ${t.message}"); try { callback.error() } catch (_: Throwable) {} }
    }

    private fun shortToByte(s: ShortArray): ByteArray { val b = ByteArray(s.size * 2); val buf = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN); for (v in s) buf.putShort(v); return b }
    override fun onDestroy() { try { engine?.unload() } catch (_: Throwable) {}; super.onDestroy() }
}