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
    override fun onLoadLanguage(l: String?, c: String?, v: String?): Int {
        val id = settings.activeVoiceId
        if (id.isNotEmpty() && vm.isVoiceInstalled(id)) engine.loadVoice(id)
        return onIsLanguageAvailable(l, c, v)
    }
    override fun onStop() { stopFlag = true }

    override fun onSynthesizeText(request: SynthesisRequest?, callback: SynthesisCallback?) {
        if (request == null || callback == null) return
        stopFlag = false
        val id = settings.activeVoiceId
        if (id.isEmpty() || !vm.isVoiceInstalled(id)) { callback.error(); return }
        if (!engine.isLoaded() && !engine.loadVoice(id)) { callback.error(); return }

        val sr = engine.sampleRate()
        val maxBuf = callback.maxBufferSize
        callback.start(sr, AudioFormat.ENCODING_PCM_16BIT, 1)
        try {
            for (sentence in splitSentences(request.text ?: "")) {
                if (stopFlag) { callback.error(); return }
                if (sentence.isBlank()) continue
                engine.synthesizeStreaming(sentence) { chunk ->
                    if (stopFlag) return@synthesizeStreaming false
                    val bytes = floatToPcm16(chunk)
                    var off = 0
                    while (off < bytes.size) {
                        if (stopFlag) return@synthesizeStreaming false
                        val n = minOf(maxBuf, bytes.size - off)
                        callback.audioAvailable(bytes, off, n)
                        off += n
                    }
                    true
                }
            }
            callback.done()
        } catch (e: Throwable) { Log.e("PLA_TTS", "Error: ${e.message}"); callback.error() }
    }

    private fun splitSentences(t: String): List<String> {
        val r = mutableListOf<String>(); val sb = StringBuilder()
        for (c in t) { sb.append(c); if (c in ".!?\n") { val s = sb.toString().trim(); if (s.isNotEmpty()) r.add(s); sb.clear() } }
        val rem = sb.toString().trim(); if (rem.isNotEmpty()) r.add(rem)
        return r.ifEmpty { listOf(t) }
    }

    private fun floatToPcm16(s: FloatArray): ByteArray {
        val b = ByteArray(s.size * 2); val buf = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
        for (v in s) buf.putShort((v * 32767f).toInt().coerceIn(-32768, 32767).toShort())
        return b
    }

    override fun onDestroy() { engine.unload(); super.onDestroy() }
}