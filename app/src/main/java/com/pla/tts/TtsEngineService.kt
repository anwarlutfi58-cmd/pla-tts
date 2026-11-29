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
        try {
            voices = VoiceManager(this)
            engine = TtsEngine(this)
            writeDiag("Service dibuat OK")
        } catch (e: Throwable) {
            writeDiag("onCreate GAGAL: ${e.message}")
            Log.e(TAG, "onCreate gagal", e)
        }
    }

    private fun installed(): Boolean = try {
        voices?.isInstalled(VoiceCatalog.INDONESIA_ID) == true
    } catch (_: Throwable) { false }

    private fun isIndonesian(language: String?): Boolean {
        if (language.isNullOrEmpty()) return false
        val lang = language.lowercase().trim()
        return lang == "ind" || lang == "id" || lang == "in" ||
            lang == "id-id" || lang == "in-id" || lang == "ind-idn"
    }

    // Pre-load model di sini supaya siap SEBELUM synthesize pertama
    private fun ensureModelLoaded() {
        if (modelReady) return
        try {
            val eng = engine ?: return
            if (installed() && eng.load(VoiceCatalog.INDONESIA_ID)) {
                modelReady = true
                writeDiag("Model pre-loaded OK")
            }
        } catch (e: Throwable) {
            writeDiag("Pre-load gagal: ${e.message}")
        }
    }

    override fun onIsLanguageAvailable(
        language: String?, country: String?, variant: String?
    ): Int {
        if (!isIndonesian(language)) return TextToSpeech.LANG_NOT_SUPPORTED
        if (!installed()) return TextToSpeech.LANG_MISSING_DATA
        val c = country.orEmpty()
        return when {
            c.isEmpty() -> TextToSpeech.LANG_AVAILABLE
            c.equals("ID", true) || c.equals("IDN", true) ->
                if (variant.isNullOrEmpty()) TextToSpeech.LANG_COUNTRY_AVAILABLE
                else TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE
            else -> TextToSpeech.LANG_AVAILABLE
        }
    }

    override fun onLoadLanguage(
        language: String?, country: String?, variant: String?
    ): Int {
        val result = onIsLanguageAvailable(language, country, variant)
        if (result >= TextToSpeech.LANG_AVAILABLE) {
            ensureModelLoaded()
        }
        return result
    }

    override fun onGetLanguage(): Array<String> = arrayOf("ind", "IDN", "")

    override fun onGetVoices(): MutableList<Voice> {
        if (!installed()) return mutableListOf()
        return mutableListOf(
            Voice(
                VoiceCatalog.INDONESIA_ID, Locale("id", "ID"),
                Voice.QUALITY_HIGH, Voice.LATENCY_NORMAL, false,
                setOf(TextToSpeech.Engine.KEY_FEATURE_EMBEDDED_SYNTHESIS)
            )
        )
    }

    override fun onGetDefaultVoiceNameFor(
        language: String?, country: String?, variant: String?
    ): String? = if (onIsLanguageAvailable(language, country, variant) >= TextToSpeech.LANG_AVAILABLE)
        VoiceCatalog.INDONESIA_ID else null

    override fun onIsValidVoiceName(voiceName: String?): Int {
        if (voiceName.isNullOrEmpty() || !installed()) return TextToSpeech.ERROR
        val name = voiceName.lowercase()
        return if (name == VoiceCatalog.INDONESIA_ID || name.startsWith("id") ||
            name == "in-id" || name == "ind-idn") TextToSpeech.SUCCESS
        else TextToSpeech.ERROR
    }

    override fun onLoadVoice(voiceName: String?): Int {
        val result = onIsValidVoiceName(voiceName)
        if (result == TextToSpeech.SUCCESS) ensureModelLoaded()
        return result
    }

    override fun onStop() { stopped = true }

    override fun onSynthesizeText(
        request: SynthesisRequest?, callback: SynthesisCallback?
    ) {
        if (request == null || callback == null) return
        stopped = false

        try {
            val text = request.charSequenceText?.toString().orEmpty()
            if (text.isBlank()) { callback.done(); return }

            val vm = voices ?: run {
                callback.error(TextToSpeech.ERROR_SERVICE); callback.done(); return
            }
            if (!vm.hasFiles(VoiceCatalog.INDONESIA_ID)) {
                callback.error(TextToSpeech.ERROR_NOT_INSTALLED_YET); callback.done(); return
            }

            val eng = engine ?: run {
                callback.error(TextToSpeech.ERROR_SERVICE); callback.done(); return
            }

            // Load hanya jika belum ready (seharusnya sudah dari onLoadLanguage)
            if (!modelReady) {
                if (!eng.load(VoiceCatalog.INDONESIA_ID)) {
                    writeDiag("load GAGAL saat synthesize")
                    callback.error(TextToSpeech.ERROR_SYNTHESIS); callback.done(); return
                }
                modelReady = true
            }

            val started = callback.start(eng.sampleRate(), AudioFormat.ENCODING_PCM_16BIT, 1)
            if (started != TextToSpeech.SUCCESS) {
                callback.error(TextToSpeech.ERROR_OUTPUT); callback.done(); return
            }

            val rate = request.speechRate.takeIf { it > 0 }?.div(100.0f) ?: 1.0f
            val pitch = request.pitch.takeIf { it > 0 }?.div(100.0f) ?: 1.0f
            var outputFailed = false

            // Langsung proses seluruh teks tanpa pemecahan untuk screen reader
            val success = eng.synthesize(
                id = VoiceCatalog.INDONESIA_ID,
                text = text,
                speechRate = rate,
                pitch = pitch
            ) { chunk ->
                if (stopped) false
                else {
                    val max = callback.maxBufferSize.coerceAtLeast(1)
                    var offset = 0; var ok = true
                    while (offset < chunk.size && ok) {
                        val n = minOf(max, chunk.size - offset)
                        ok = callback.audioAvailable(chunk, offset, n) == TextToSpeech.SUCCESS
                        offset += n
                    }
                    if (!ok) outputFailed = true
                    ok
                }
            }

            when {
                stopped -> callback.error(TextToSpeech.STOPPED)
                outputFailed -> callback.error(TextToSpeech.ERROR_OUTPUT)
                !success -> callback.error(TextToSpeech.ERROR_SYNTHESIS)
            }
            callback.done()

        } catch (e: Throwable) {
            writeDiag("EXCEPTION: ${e.javaClass.simpleName}: ${e.message}")
            Log.e(TAG, "synthesize exception", e)
            try { callback.error(TextToSpeech.ERROR_SYNTHESIS) } catch (_: Throwable) {}
            try { callback.done() } catch (_: Throwable) {}
        }
    }

    override fun onDestroy() {
        try { engine?.unload() } catch (_: Throwable) {}
        modelReady = false
        super.onDestroy()
    }

    private fun writeDiag(msg: String) {
        try {
            val f = File(filesDir, "tts-diag.txt")
            f.appendText("${System.currentTimeMillis()}: $msg\n")
            if (f.length() > 8000) f.writeText(f.readText().takeLast(4000))
        } catch (_: Throwable) {}
    }

    companion object { private const val TAG = "PLA_TTS" }
}