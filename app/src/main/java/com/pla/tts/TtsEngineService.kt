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

    private lateinit var engine: SherpaTtsEngine
    private lateinit var vm: VoiceManager
    private lateinit var settings: PlaSettings
    @Volatile private var stopFlag = false

    override fun onCreate() {
        super.onCreate()
        vm = VoiceManager(this)
        settings = PlaSettings(this)
        engine = SherpaTtsEngine(this)
    }

    override fun onIsLanguageAvailable(lang: String?, country: String?, variant: String?): Int {
        val l = lang?.lowercase() ?: ""
        return when {
            l == "ind" || l == "id" || l == "in" -> TextToSpeech.LANG_COUNTRY_AVAILABLE
            l == "eng" || l == "en" -> TextToSpeech.LANG_AVAILABLE
            else -> TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    override fun onGetLanguage(): Array<String> = arrayOf("ind", "IDN", "")

    override fun onLoadLanguage(lang: String?, country: String?, variant: String?): Int {
        val activeId = settings.activeVoiceId
        if (activeId.isNotEmpty() && vm.isVoiceInstalled(activeId)) {
            engine.loadVoice(activeId)
        }
        return onIsLanguageAvailable(lang, country, variant)
    }

    override fun onStop() { stopFlag = true }

    override fun onSynthesizeText(request: SynthesisRequest?, callback: SynthesisCallback?) {
        if (request == null || callback == null) return
        stopFlag = false

        val activeId = settings.activeVoiceId
        if (activeId.isEmpty() || !vm.isVoiceInstalled(activeId)) {
            callback.error()
            return
        }

        if (!engine.isLoaded()) {
            if (!engine.loadVoice(activeId)) { callback.error(); return }
        }

        val sr = engine.sampleRate()
        val maxBuf = callback.maxBufferSize
        callback.start(sr, AudioFormat.ENCODING_PCM_16BIT, 1)

        try {
            val text = request.text ?: ""
            val sentences = splitSentences(text)

            for (sentence in sentences) {
                if (stopFlag) { callback.error(); return }
                if (sentence.isBlank()) continue

                engine.synthesizeStreaming(sentence) { chunk ->
                    if (stopFlag) return@synthesizeStreaming false
                    val pcmBytes = floatToPcm16(chunk)
                    var offset = 0
                    while (offset < pcmBytes.size) {
                        if (stopFlag) return@synthesizeStreaming false
                        val n = minOf(maxBuf, pcmBytes.size - offset)
                        callback.audioAvailable(pcmBytes, offset, n)
                        offset += n
                    }
                    true
                }
            }
            callback.done()
        } catch (e: Throwable) {
            Log.e("PLA_TTS", "Synthesis error: ${e.message}")
            callback.error()
        }
    }

    private fun splitSentences(text: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        for (ch in text) {
            sb.append(ch)
            if (ch == '.' || ch == '!' || ch == '?' || ch == '\n') {
                val s = sb.toString().trim()
                if (s.isNotEmpty()) result.add(s)
                sb.clear()
            }
        }
        val remaining = sb.toString().trim()
        if (remaining.isNotEmpty()) result.add(remaining)
        return result.ifEmpty { listOf(text) }
    }

    private fun floatToPcm16(samples: FloatArray): ByteArray {
        val bytes = ByteArray(samples.size * 2)
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples) {
            val v = (s * 32767f).toInt().coerceIn(-32768, 32767)
            buf.putShort(v.toShort())
        }
        return bytes
    }

    override fun onDestroy() {
        engine.unload()
        super.onDestroy()
    }
}