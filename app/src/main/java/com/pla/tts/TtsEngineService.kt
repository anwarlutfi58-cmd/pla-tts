package com.pla.tts

import android.media.AudioFormat
import android.speech.tts.SynthesisCallback
import android.speech.tts.SynthesisRequest
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService
import android.speech.tts.Voice
import android.util.Log
import java.util.Locale

class TtsEngineService : TextToSpeechService() {
    private lateinit var engine: TtsEngine
    private lateinit var voices: VoiceManager

    @Volatile
    private var stopped = false

    override fun onCreate() {
        super.onCreate()
        voices = VoiceManager(this)
        engine = TtsEngine(this)
        Log.i("PLA_TTS", "Service TTS dibuat")
    }

    private fun installed(): Boolean =
        voices.isInstalled(VoiceCatalog.INDONESIA_ID)

    private fun isIndonesian(language: String?): Boolean =
        language.equals("ind", ignoreCase = true) ||
            language.equals("id", ignoreCase = true)

    override fun onIsLanguageAvailable(
        language: String?,
        country: String?,
        variant: String?
    ): Int {
        if (!isIndonesian(language)) {
            return TextToSpeech.LANG_NOT_SUPPORTED
        }

        if (!installed()) {
            return TextToSpeech.LANG_MISSING_DATA
        }

        val requestedCountry = country.orEmpty()

        return when {
            requestedCountry.isEmpty() ->
                TextToSpeech.LANG_AVAILABLE

            requestedCountry.equals("ID", true) ||
                requestedCountry.equals("IDN", true) -> {
                if (variant.isNullOrEmpty()) {
                    TextToSpeech.LANG_COUNTRY_AVAILABLE
                } else {
                    TextToSpeech.LANG_NOT_SUPPORTED
                }
            }

            else -> TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    override fun onLoadLanguage(
        language: String?,
        country: String?,
        variant: String?
    ): Int {
        // Jangan memuat model native di sini.
        // Android dapat memanggil metode ini saat hanya memeriksa bahasa.
        return onIsLanguageAvailable(language, country, variant)
    }

    override fun onGetLanguage(): Array<String> =
        arrayOf("ind", "IDN", "")

    override fun onGetVoices(): MutableList<Voice> {
        if (!installed()) return mutableListOf()

        return mutableListOf(
            Voice(
                VoiceCatalog.INDONESIA_ID,
                Locale("id", "ID"),
                Voice.QUALITY_HIGH,
                Voice.LATENCY_NORMAL,
                false,
                setOf(TextToSpeech.Engine.KEY_FEATURE_EMBEDDED_SYNTHESIS)
            )
        )
    }

    override fun onGetDefaultVoiceNameFor(
        language: String?,
        country: String?,
        variant: String?
    ): String? {
        return if (
            onIsLanguageAvailable(language, country, variant) >=
            TextToSpeech.LANG_AVAILABLE
        ) {
            VoiceCatalog.INDONESIA_ID
        } else {
            null
        }
    }

    override fun onIsValidVoiceName(voiceName: String?): Int {
        return if (
            voiceName == VoiceCatalog.INDONESIA_ID && installed()
        ) {
            TextToSpeech.SUCCESS
        } else {
            TextToSpeech.ERROR
        }
    }

    override fun onLoadVoice(voiceName: String?): Int {
        // Pemuatan berat dilakukan pada thread sintesis.
        return if (
            voiceName == VoiceCatalog.INDONESIA_ID && installed()
        ) {
            TextToSpeech.SUCCESS
        } else {
            TextToSpeech.ERROR
        }
    }

    override fun onStop() {
        stopped = true
    }

    override fun onSynthesizeText(
        request: SynthesisRequest?,
        callback: SynthesisCallback?
    ) {
        if (request == null || callback == null) return

        stopped = false

        val text = request.charSequenceText?.toString().orEmpty()

        if (text.isBlank()) {
            callback.done()
            return
        }

        val requestedVoice = request.voiceName
        val voiceId = if (
            requestedVoice.isNullOrEmpty() ||
            requestedVoice == VoiceCatalog.INDONESIA_ID
        ) {
            VoiceCatalog.INDONESIA_ID
        } else {
            callback.error(TextToSpeech.ERROR_INVALID_REQUEST)
            callback.done()
            return
        }

        if (!voices.hasFiles(voiceId)) {
            callback.error(TextToSpeech.ERROR_NOT_INSTALLED_YET)
            callback.done()
            return
        }

        if (!engine.load(voiceId)) {
            callback.error(TextToSpeech.ERROR_SYNTHESIS)
            callback.done()
            return
        }

        val started = callback.start(
            engine.sampleRate(),
            AudioFormat.ENCODING_PCM_16BIT,
            1
        )

        if (started != TextToSpeech.SUCCESS) {
            callback.error(TextToSpeech.ERROR_OUTPUT)
            callback.done()
            return
        }

        val systemRate = request.speechRate
            .takeIf { it > 0 }
            ?.div(100.0f)
            ?: 1.0f

        val systemPitch = request.pitch
            .takeIf { it > 0 }
            ?.div(100.0f)
            ?: 1.0f

        var outputFailed = false

        val success = engine.synthesize(
            id = voiceId,
            text = text,
            speechRate = systemRate,
            pitch = systemPitch
        ) { chunk ->
            if (stopped) {
                false
            } else {
                val maximum = callback.maxBufferSize.coerceAtLeast(1)
                var offset = 0
                var accepted = true

                while (offset < chunk.size && accepted) {
                    val count = minOf(maximum, chunk.size - offset)
                    val result = callback.audioAvailable(
                        chunk,
                        offset,
                        count
                    )

                    accepted = result == TextToSpeech.SUCCESS
                    offset += count
                }

                if (!accepted) outputFailed = true
                accepted
            }
        }

        when {
            stopped -> callback.error(TextToSpeech.STOPPED)
            outputFailed -> callback.error(TextToSpeech.ERROR_OUTPUT)
            !success -> callback.error(TextToSpeech.ERROR_SYNTHESIS)
        }

        Log.i(
            "PLA_TTS",
            "Synthesis success=$success stopped=$stopped " +
                "outputFailed=$outputFailed"
        )

        callback.done()
    }

    override fun onDestroy() {
        engine.unload()
        super.onDestroy()
    }
}