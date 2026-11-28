package com.pla.tts

import android.media.AudioFormat
import android.speech.tts.SynthesisCallback
import android.speech.tts.SynthesisRequest
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService
import android.speech.tts.Voice
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

class TtsEngineService : TextToSpeechService() {
    private var engine: TtsEngine? = null
    private var vm: VoiceManager? = null
    private var settings: PlaSettings? = null
    @Volatile private var stopFlag = false
    @Volatile private var initialized = false

    private fun ensureInit() {
        if (initialized) return
        try {
            vm = VoiceManager(this)
            settings = PlaSettings(this)
            engine = TtsEngine(this)
            initialized = true
            val id = settings?.activeVoiceId ?: ""
            if (id.isNotEmpty() && vm?.isInstalled(id) == true) {
                Thread { try { engine?.load(id); engine?.synthesize(" "); Log.i("PLA_TTS", "pre-warm done") } catch (_: Throwable) {} }.start()
            }
        } catch (e: Throwable) { Log.e("PLA_TTS", "init fail: ${e.message}") }
    }

    override fun onCreate() { super.onCreate(); ensureInit() }

    override fun onIsLanguageAvailable(l: String?, c: String?, v: String?): Int {
        ensureInit()
        val lang = l?.lowercase() ?: ""
        return when {
            lang == "ind" || lang == "id" || lang == "in" -> TextToSpeech.LANG_COUNTRY_AVAILABLE
            lang == "jav" || lang == "jv" -> TextToSpeech.LANG_COUNTRY_AVAILABLE
            lang == "sun" || lang == "su" -> TextToSpeech.LANG_COUNTRY_AVAILABLE
            lang == "eng" || lang == "en" -> TextToSpeech.LANG_AVAILABLE
            else -> TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    override fun onGetVoices(): MutableList<Voice> {
        ensureInit()
        val voices = mutableListOf<Voice>()
        val installed = vm?.installedVoices() ?: emptyList()
        for (entry in installed) {
            val locale = when (entry.langCode) {
                "ind" -> Locale("id", "ID")
                "jav" -> Locale("jv", "")
                "sun" -> Locale("su", "")
                else -> Locale("en", "US")
            }
            val quality = when {
                entry.quality.contains("High", ignoreCase = true) -> Voice.QUALITY_HIGH
                entry.quality.contains("Low", ignoreCase = true) -> Voice.QUALITY_LOW
                else -> Voice.QUALITY_NORMAL
            }
            voices.add(Voice(entry.id, locale, quality, Voice.LATENCY_NORMAL, false, emptySet()))
        }
        if (voices.isEmpty()) {
            voices.add(Voice("default", Locale("id", "ID"), Voice.QUALITY_NORMAL, Voice.LATENCY_NORMAL, false, emptySet()))
        }
        return voices
    }

    override fun onGetDefaultVoiceNameFor(lang: String?, country: String?, variant: String?): String? {
        ensureInit()
        val l = lang?.lowercase() ?: ""
        val installed = vm?.installedVoices() ?: emptyList()
        val match = installed.find { 
            when (l) {
                "ind", "id", "in" -> it.langCode == "ind"
                "jav", "jv" -> it.langCode == "jav"
                "sun", "su" -> it.langCode == "sun"
                else -> it.langCode == "ind"
            }
        }
        return match?.id ?: installed.firstOrNull()?.id
    }

    override fun onGetLanguage(): Array<String> {
        ensureInit()
        val id = settings?.activeVoiceId ?: ""
        val entry = VoiceCatalog.findById(id)
        val lang = entry?.langCode ?: "ind"
        val country = if (lang == "ind") "IDN" else ""
        return arrayOf(lang, country, "")
    }

    override fun onLoadLanguage(l: String?, c: String?, v: String?): Int {
        ensureInit()
        val lang = l?.lowercase() ?: ""
        val installed = vm?.installedVoices() ?: emptyList()
        val match = installed.find {
            when (lang) {
                "ind", "id", "in" -> it.langCode == "ind"
                "jav", "jv" -> it.langCode == "jav"
                "sun", "su" -> it.langCode == "sun"
                "eng", "en" -> it.langCode == "eng" || it.engine == EngineType.PIPER
                else -> it.id == settings?.activeVoiceId
            }
        }
        val loadId = match?.id ?: settings?.activeVoiceId ?: ""
        if (loadId.isNotEmpty() && vm?.isInstalled(loadId) == true && engine?.isLoaded() != true) {
            engine?.load(loadId)
        }
        return onIsLanguageAvailable(l, c, v)
    }

    override fun onStop() { stopFlag = true }

    override fun onSynthesizeText(request: SynthesisRequest?, callback: SynthesisCallback?) {
        if (request == null || callback == null) return
        ensureInit()
        stopFlag = false
        try {
            val lang = request.language?.lowercase() ?: ""
            val installed = vm?.installedVoices() ?: emptyList()
            val match = installed.find {
                when (lang) {
                    "ind", "id", "in" -> it.langCode == "ind"
                    "jav", "jv" -> it.langCode == "jav"
                    "sun", "su" -> it.langCode == "sun"
                    "eng", "en" -> it.langCode == "eng" || it.engine == EngineType.PIPER
                    else -> it.id == settings?.activeVoiceId
                }
            }
            val id = match?.id ?: settings?.activeVoiceId ?: ""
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