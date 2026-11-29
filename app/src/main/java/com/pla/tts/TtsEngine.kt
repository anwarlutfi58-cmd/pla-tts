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

            val config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(vits = vits, numThreads = 4, debug = false, provider = "cpu"),
                maxNumSentences = 1, silenceScale = 0.05f
            )

            val created = OfflineTts(assetManager = null, config = config)
            nativeSampleRate = created.sampleRate().takeIf { it > 0 } ?: 22050
            tts = created; loadedId = id
            warmup(created)
            Log.i(TAG, "Loaded+warm SR=$nativeSampleRate threads=4")
            true
        } catch (e: Throwable) {
            Log.e(TAG, "Load gagal", e); unload(); false
        }
    }

    private fun warmup(engine: OfflineTts) {
        if (warmedUp) return
        try {
            engine.generateWithConfigAndCallback("tes.", GenerationConfig(sid = 0, speed = 1f, silenceScale = 0.05f)) { 1 }
            warmedUp = true
        } catch (_: Throwable) { warmedUp = true }
    }

    @Synchronized
    fun synthesize(
        id: String, text: String, speechRate: Float, pitch: Float,
        volumePercent: Int = 100, emit: (ByteArray) -> Boolean
    ): Boolean {
        if (!load(id)) return false
        val cleanText = text.trim()
        if (cleanText.isBlank()) return true
        val engine = tts ?: return false

        return try {
            val safeSpeed = speechRate.coerceIn(0.5f, 2.0f)
            val safePitch = pitch.coerceIn(0.5f, 2.0f)
            val gain = volumePercent.coerceIn(0, 200) / 100f
            var sentAny = false; var failed = false; var total = 0; var sr = nativeSampleRate

            val pieces = if (cleanText.length <= 200) listOf(cleanText) else splitForLowRam(cleanText)

            for (piece in pieces) {
                if (piece.isBlank() || failed) continue
                val gc = GenerationConfig(sid = 0, speed = safeSpeed, silenceScale = 0.05f)
                val audio: GeneratedAudio = engine.generateWithConfigAndCallback(piece, gc) { samples ->
                    if (samples.isEmpty()) 1
                    else {
                        total += samples.size
                        val processed = if (abs(safePitch - 1f) < 0.01f) samples else resamplePitch(samples, safePitch)
                        val ok = emitWithGain(processed, gain, emit)
                        if (ok) { sentAny = true; 1 } else { failed = true; 0 }
                    }
                }
                if (audio.sampleRate > 0) { sr = audio.sampleRate; nativeSampleRate = sr }
                if (failed) break
            }

            if (sentAny && !failed) { runCatching { VoiceManager(context).markTested(sr, total) }; true }
            else false
        } catch (e: Throwable) { Log.e(TAG, "Synth gagal", e); false }
    }

    fun sampleRate(): Int = nativeSampleRate

    private fun emitWithGain(samples: FloatArray, gain: Float, emit: (ByteArray) -> Boolean): Boolean {
        if (samples.isEmpty()) return true
        val chunk = 4096; var off = 0
        while (off < samples.size) {
            val n = minOf(chunk, samples.size - off)
            val pcm = ByteArray(n * 2)
            val buf = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until n) {
                val amplified = samples[off + i] * gain
                val v = (amplified.coerceIn(-1f, 1f) * 32767f).roundToInt().coerceIn(-32768, 32767)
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

    private fun splitForLowRam(text: String): List<String> {
        val sents = text.replace("\n", " ").split(Regex("(?<=[.!?])\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
        val r = mutableListOf<String>()
        for (s in sents.ifEmpty { listOf(text) }) { if (s.length <= 150) r.add(s) else r.addAll(splitLong(s, 150)) }
        return r
    }

    private fun splitLong(t: String, max: Int): List<String> {
        val w = t.split(Regex("\\s+")).filter { it.isNotBlank() }; val r = mutableListOf<String>(); val sb = StringBuilder()
        for (x in w) { if (sb.isNotEmpty() && sb.length + 1 + x.length > max) { r.add(sb.toString()); sb.clear() }; if (sb.isNotEmpty()) sb.append(' '); sb.append(x); if (sb.length >= max) { r.add(sb.toString()); sb.clear() } }
        if (sb.isNotEmpty()) r.add(sb.toString()); return r
    }

    private fun resamplePitch(inp: FloatArray, p: Float): FloatArray {
        if (inp.isEmpty()) return inp
        val len = (inp.size / p).roundToInt().coerceAtLeast(1)
        return FloatArray(len) { i -> val pos = i * p; val l = pos.toInt().coerceIn(0, inp.lastIndex); val r = (l + 1).coerceIn(0, inp.lastIndex); val f = pos - l; inp[l] * (1f - f) + inp[r] * f }
    }

    @Synchronized fun unload() { runCatching { tts?.free() }; tts = null; loadedId = null; warmedUp = false }
    companion object { private const val TAG = "PLA_TTS" }
}