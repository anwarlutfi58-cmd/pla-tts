package com.pla.tts

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.GeneratedAudio
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tanh

class TtsEngine(private val context: Context) {
    private var tts: OfflineTts? = null
    private var loadedId: String? = null
    private var nativeSampleRate = 22050
    @Volatile private var warmedUp = false

    @Synchronized
    fun load(id: String): Boolean {
        if (id == loadedId && tts != null) return true
        unload()
        if (id != VoiceCatalog.INDONESIA_ID) return false
        val vm = VoiceManager(context)
        if (!vm.hasFiles(id)) return false

        return try {
            val configFile = findConfigFile(vm.voiceDirectory) ?: return false
            val configJson = JSONObject(configFile.readText())
            val inference = configJson.optJSONObject("inference")

            val vits = OfflineTtsVitsModelConfig(
                model = vm.modelFile.absolutePath, lexicon = "",
                tokens = vm.tokensFile.absolutePath,
                dataDir = vm.espeakDirectory.absolutePath,
                noiseScale = inference?.optDouble("noise_scale", 0.667)?.toFloat() ?: 0.667f,
                noiseScaleW = inference?.optDouble("noise_w", 0.8)?.toFloat() ?: 0.8f,
                lengthScale = inference?.optDouble("length_scale", 1.0)?.toFloat() ?: 1.0f
            )

            // maxNumSentences=1 PENTING: memicu multi-batch streaming
            val config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(vits = vits, numThreads = 4, debug = false, provider = "cpu"),
                maxNumSentences = 1, silenceScale = 0.1f
            )

            val created = OfflineTts(assetManager = null, config = config)
            nativeSampleRate = created.sampleRate().takeIf { it > 0 } ?: 22050
            tts = created; loadedId = id
            warmup(created)
            true
        } catch (e: Throwable) { Log.e(TAG, "Load gagal", e); unload(); false }
    }

    private fun warmup(engine: OfflineTts) {
        if (warmedUp) return
        try { engine.generateWithConfigAndCallback("tes.", GenerationConfig(sid = 0, speed = 1f, silenceScale = 0.1f)) { 1 }; warmedUp = true }
        catch (_: Throwable) { warmedUp = true }
    }

    private fun expandAcronyms(text: String): String {
        val acronyms = mapOf(
            "TTS" to "T T S", "CSR" to "C S R", "PLA" to "P L A",
            "AI" to "A I", "UI" to "U I", "APK" to "A P K",
            "URL" to "U R L", "SMS" to "S M S", "GPS" to "G P S",
            "WiFi" to "Wi Fi", "USB" to "U S B", "RAM" to "R A M",
            "ROM" to "R O M", "CPU" to "C P U", "GPU" to "G P U",
            "HP" to "H P", "WA" to "W A", "IG" to "I G",
            "FB" to "F B", "YT" to "Y T", "TV" to "T V",
            "ID" to "I D", "OK" to "O K"
        )
        var result = text
        for ((acr, exp) in acronyms) result = result.replace(Regex("\\b$acr\\b", RegexOption.IGNORE_CASE), exp)
        return result
    }

    /**
     * KUNCI LATENCY RENDAH:
     * Sherpa-ONNX hanya stream audio per-batch jika jumlah kalimat > maxNumSentences.
     * Dengan maxNumSentences=1, kita pastikan teks punya 2+ kalimat agar
     * batch pertama langsung dikirim ke speaker sementara sisanya masih diproses.
     * Untuk teks pendek screen reader, pecah per kata/frasa + tambah titik.
     */
    private fun prepareForStreaming(text: String): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return trimmed

        // Jika sudah punya 2+ kalimat alami, biarkan apa adanya
        val naturalSentences = trimmed.split(Regex("[.!?]+")).filter { it.isNotBlank() }
        if (naturalSentences.size >= 2) return trimmed

        // Teks pendek (screen reader): pecah jadi frasa 2-3 kata + titik
        // Ini memaksa multi-batch sehingga audio pertama keluar lebih cepat
        val words = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.size <= 2) {
            // Sangat pendek: tambahkan kalimat dummy kecil di akhir
            // agar x_size=2 > maxNumSentences=1 → multi-batch aktif
            return "$trimmed. ."
        }

        // Pecah per grup 2 kata, masing-masing jadi "kalimat"
        val chunks = mutableListOf<String>()
        var i = 0
        while (i < words.size) {
            val end = minOf(i + 2, words.size)
            val chunk = words.subList(i, end).joinToString(" ")
            chunks.add(chunk)
            i = end
        }
        return chunks.joinToString(". ") + "."
    }

    @Synchronized
    fun synthesize(
        id: String, text: String, speechRate: Float, pitch: Float,
        volumePercent: Int = 150, emit: (ByteArray) -> Boolean
    ): Boolean {
        if (!load(id)) return false
        val expanded = expandAcronyms(text.trim())
        if (expanded.isBlank()) return true
        val engine = tts ?: return false

        return try {
            val safeSpeed = speechRate.coerceIn(0.5f, 3.0f)
            val safePitch = pitch.coerceIn(0.5f, 2.0f)
            val gain = volumePercent.coerceIn(0, 400) / 100f
            var sentAny = false; var failed = false; var total = 0; var sr = nativeSampleRate

            // Siapkan teks untuk streaming latency rendah
            val prepared = prepareForStreaming(expanded)

            val gc = GenerationConfig(sid = 0, speed = safeSpeed, silenceScale = 0.1f)
            val audio: GeneratedAudio = engine.generateWithConfigAndCallback(prepared, gc) { samples ->
                if (samples.isEmpty()) 1
                else {
                    total += samples.size
                    val processed = if (abs(safePitch - 1f) < 0.01f) samples else resamplePitch(samples, safePitch)
                    val ok = emitWithSoftGain(processed, gain, emit)
                    if (ok) { sentAny = true; 1 } else { failed = true; 0 }
                }
            }

            if (audio.sampleRate > 0) { sr = audio.sampleRate; nativeSampleRate = sr }

            // Trailing silence 80ms agar kata terakhir tidak terpotong
            if (sentAny && !failed) {
                val padSamples = (sr * 0.08).toInt()
                emit(ByteArray(padSamples * 2))
                runCatching { VoiceManager(context).markTested(sr, total + padSamples) }
                true
            } else false
        } catch (e: Throwable) { Log.e(TAG, "Synth gagal", e); false }
    }

    fun sampleRate(): Int = nativeSampleRate

    private fun emitWithSoftGain(samples: FloatArray, gain: Float, emit: (ByteArray) -> Boolean): Boolean {
        if (samples.isEmpty()) return true
        val chunk = 4096; var off = 0
        while (off < samples.size) {
            val n = minOf(chunk, samples.size - off)
            val pcm = ByteArray(n * 2)
            val buf = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until n) {
                val amplified = samples[off + i] * gain
                val softened = if (gain > 1f) tanh(amplified.toDouble()).toFloat() else amplified
                val v = (softened.coerceIn(-1f, 1f) * 32767f).roundToInt().coerceIn(-32768, 32767)
                buf.putShort(v.toShort())
            }
            if (!emit(pcm)) return false
            off += n
        }
        return true
    }

    private fun findConfigFile(dir: File): File? {
        listOf(File(dir, "${VoiceCatalog.MODEL_FILE}.json"), File(dir, "id_ID-news_tts-medium.onnx.json"), File(dir, "config.json"))
            .firstOrNull { it.isFile }?.let { return it }
        return dir.listFiles()?.firstOrNull { it.isFile && it.name.endsWith(".onnx.json") }
    }

    private fun resamplePitch(inp: FloatArray, p: Float): FloatArray {
        if (inp.isEmpty()) return inp
        val len = (inp.size / p).roundToInt().coerceAtLeast(1)
        return FloatArray(len) { i -> val pos = i * p; val l = pos.toInt().coerceIn(0, inp.lastIndex); val r = (l + 1).coerceIn(0, inp.lastIndex); val f = pos - l; inp[l] * (1f - f) + inp[r] * f }
    }

    @Synchronized fun unload() { runCatching { tts?.free() }; tts = null; loadedId = null; warmedUp = false }
    companion object { private const val TAG = "PLA_TTS" }
}