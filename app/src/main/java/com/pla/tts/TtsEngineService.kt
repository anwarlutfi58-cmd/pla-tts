package com.pla.tts

import android.media.AudioFormat
import android.speech.tts.SynthesisCallback
import android.speech.tts.SynthesisRequest
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService
import android.speech.tts.Voice
import android.util.Log
import java.io.File
import java.util.Locale

class TtsEngineService : TextToSpeechService() {
    private var engine: TtsEngine? = null
    private var voices: VoiceManager? = null
    @Volatile private var stopped = false
    @Volatile private var modelReady = false

    override fun onCreate() {
        super.onCreate()
        try { voices = VoiceManager(this); engine = TtsEngine(this); writeDiag("OK") }
        catch (e: Throwable) { writeDiag("FAIL: ${e.message}") }
    }

    private fun installed(): Boolean = try { voices?.isInstalled(VoiceCatalog.INDONESIA_ID) == true } catch (_: Throwable) { false }

    private fun isIndonesian(l: String?): Boolean {
        if (l.isNullOrEmpty()) return false; val s = l.lowercase().trim()
        return s == "ind" || s == "id" || s == "in" || s == "id-id" || s == "in-id" || s == "ind-idn"
    }

    private fun ensureLoaded() {
        if (modelReady) return
        try { val e = engine ?: return; if (installed() && e.load(VoiceCatalog.INDONESIA_ID)) modelReady = true } catch (_: Throwable) {}
    }

    override fun onIsLanguageAvailable(l: String?, c: String?, v: String?): Int {
        if (!isIndonesian(l)) return TextToSpeech.LANG_NOT_SUPPORTED
        if (!installed()) return TextToSpeech.LANG_MISSING_DATA
        val co = c.orEmpty()
        return when { co.isEmpty() -> TextToSpeech.LANG_AVAILABLE; co.equals("ID", true) || co.equals("IDN", true) -> if (v.isNullOrEmpty()) TextToSpeech.LANG_COUNTRY_AVAILABLE else TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE; else -> TextToSpeech.LANG_AVAILABLE }
    }

    override fun onLoadLanguage(l: String?, c: String?, v: String?): Int { val r = onIsLanguageAvailable(l, c, v); if (r >= TextToSpeech.LANG_AVAILABLE) ensureLoaded(); return r }
    override fun onGetLanguage(): Array<String> = arrayOf("ind", "IDN", "")
    override fun onGetVoices(): MutableList<Voice> { if (!installed()) return mutableListOf(); return mutableListOf(Voice(VoiceCatalog.INDONESIA_ID, Locale("id", "ID"), Voice.QUALITY_HIGH, Voice.LATENCY_LOW, false, setOf(TextToSpeech.Engine.KEY_FEATURE_EMBEDDED_SYNTHESIS))) }
    override fun onGetDefaultVoiceNameFor(l: String?, c: String?, v: String?): String? = if (onIsLanguageAvailable(l, c, v) >= TextToSpeech.LANG_AVAILABLE) VoiceCatalog.INDONESIA_ID else null
    override fun onIsValidVoiceName(n: String?): Int { if (n.isNullOrEmpty() || !installed()) return TextToSpeech.ERROR; val s = n.lowercase(); return if (s == VoiceCatalog.INDONESIA_ID || s.startsWith("id") || s == "in-id" || s == "ind-idn") TextToSpeech.SUCCESS else TextToSpeech.ERROR }
    override fun onLoadVoice(n: String?): Int { val r = onIsValidVoiceName(n); if (r == TextToSpeech.SUCCESS) ensureLoaded(); return r }
    override fun onStop() { stopped = true }

    override fun onSynthesizeText(request: SynthesisRequest?, callback: SynthesisCallback?) {
        if (request == null || callback == null) return
        stopped = false

        try {
            val text = request.charSequenceText?.toString().orEmpty()
            if (text.isBlank()) { callback.done(); return }

            val ps = PlaSettings(this)
            val sysRate = request.speechRate.takeIf { it > 0 }?.div(100f) ?: 1f
            val finalSpeed = (sysRate * ps.speed).coerceIn(0.5f, 3.0f)
            val sysPitch = request.pitch.takeIf { it > 0 }?.div(100f) ?: 1f
            val finalPitch = (sysPitch * ps.pitch).coerceIn(0.5f, 2.0f)
            val vol = ps.volume

            // === CACHE LOOKUP: INSTAN jika frasa sudah di-cache ===
            val cached = PhraseCache.get(this, text, VoiceCatalog.INDONESIA_ID, finalSpeed, finalPitch, vol)
            if (cached != null && cached.isNotEmpty()) {
                val sr = engine?.sampleRate() ?: 22050
                val started = callback.start(sr, AudioFormat.ENCODING_PCM_16BIT, 1)
                if (started == TextToSpeech.SUCCESS) {
                    val max = callback.maxBufferSize.coerceAtLeast(1)
                    var off = 0
                    while (off < cached.size && !stopped) {
                        val n = minOf(max, cached.size - off)
                        callback.audioAvailable(cached, off, n)
                        off += n
                    }
                }
                callback.done()
                return
            }

            // === FALLBACK: Neural synthesis untuk teks belum di-cache ===
            val vm = voices ?: run { callback.error(TextToSpeech.ERROR_SERVICE); callback.done(); return }
            if (!vm.hasFiles(VoiceCatalog.INDONESIA_ID)) { callback.error(TextToSpeech.ERROR_NOT_INSTALLED_YET); callback.done(); return }
            val eng = engine ?: run { callback.error(TextToSpeech.ERROR_SERVICE); callback.done(); return }
            if (!modelReady) { if (!eng.load(VoiceCatalog.INDONESIA_ID)) { callback.error(TextToSpeech.ERROR_SYNTHESIS); callback.done(); return }; modelReady = true }

            val started = callback.start(eng.sampleRate(), AudioFormat.ENCODING_PCM_16BIT, 1)
            if (started != TextToSpeech.SUCCESS) { callback.error(TextToSpeech.ERROR_OUTPUT); callback.done(); return }

            var outputFailed = false
            val success = eng.synthesize(VoiceCatalog.INDONESIA_ID, text, finalSpeed, finalPitch, vol) { chunk ->
                if (stopped) false
                else {
                    val max = callback.maxBufferSize.coerceAtLeast(1); var off = 0; var ok = true
                    while (off < chunk.size && ok) { val n = minOf(max, chunk.size - off); ok = callback.audioAvailable(chunk, off, n) == TextToSpeech.SUCCESS; off += n }
                    if (!ok) outputFailed = true; ok
                }
            }

            when { stopped -> callback.error(TextToSpeech.STOPPED); outputFailed -> callback.error(TextToSpeech.ERROR_OUTPUT); !success -> callback.error(TextToSpeech.ERROR_SYNTHESIS) }
            callback.done()
        } catch (e: Throwable) {
            writeDiag("ERR: ${e.message}")
            try { callback.error(TextToSpeech.ERROR_SYNTHESIS) } catch (_: Throwable) {}
            try { callback.done() } catch (_: Throwable) {}
        }
    }

    override fun onDestroy() { try { engine?.unload() } catch (_: Throwable) {}; modelReady = false; super.onDestroy() }
    private fun writeDiag(m: String) { try { val f = File(filesDir, "tts-diag.txt"); f.appendText("${System.currentTimeMillis()}: $m\n"); if (f.length() > 8000) f.writeText(f.readText().takeLast(4000)) } catch (_: Throwable) {} }
    companion object { private const val TAG = "PLA_TTS" }
}