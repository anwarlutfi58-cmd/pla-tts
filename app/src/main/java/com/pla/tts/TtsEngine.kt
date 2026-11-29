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
                model = vm.modelFile.absolutePath,
                lexicon = "",
                tokens = vm.tokensFile.absolutePath,
                dataDir = vm.espeakDirectory.absolutePath,
                noiseScale = inference?.optDouble("noise_scale", 0.667)?.toFloat() ?: 0.667f,
                noiseScaleW = inference?.optDouble("noise_w", 0.8)?.toFloat() ?: 0.8f,
                lengthScale = inference?.optDouble("length_scale", 1.0)?.toFloat() ?: 1.0f
            )

            val config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    vits = vits,
                    numThreads = 4,
                    debug = false,
                    provider = "cpu"
                ),
                maxNumSentences = 1,
                silenceScale = 0.05f
            )

            val created = OfflineTts(assetManager = null, config = config)
            nativeSampleRate = created.sampleRate().takeIf { it > 0 } ?: 22050
            tts = created
            loadedId = id

            // WARMUP: jalankan inference kecil supaya ONNX Runtime
            // kompilasi & optimisasi graph SEKARANG, bukan saat request pertama
            warmup(created)

            Log.i(TAG, "Model loaded + warmed up. SR=$nativeSampleRate threads=4")
            true
        } catch (error: Throwable) {
            Log.e(TAG, "Load gagal", error)
            unload()
            false
        }
    }

    private fun warmup(engine: OfflineTts) {
        if (warmedUp) return
        try {
            val genConfig = GenerationConfig(sid = 0, speed = 1.0f, silenceScale = 0.05f)
            // Inferensi pendek untuk memicu JIT compilation
            engine.generateWithConfigAndCallback(text = "tes.", config = genConfig) { 1 }
            warmedUp = true
            Log.i(TAG, "Warmup selesai")
        } catch (e: Throwable) {
            Log.w(TAG, "Warmup gagal (tidak fatal)", e)
            warmedUp = true // tetap tandai agar tidak retry terus
        }
    }

    @Synchronized
    fun synthesize(
        id: String, text: String, speechRate: Float, pitch: Float,
        emit: (ByteArray) -> Boolean
    ): Boolean {
        if (!load(id)) return false
        val cleanText = text.trim()
        if (cleanText.isBlank()) return true
        val engine = tts ?: return false

        return try {
            val safeSpeed = speechRate.coerceIn(0.5f, 2.0f)
            val safePitch = pitch.coerceIn(0.5f, 2.0f)
            var sentAnyAudio = false
            var outputFailed = false
            var totalSamples = 0
            var resultSampleRate = nativeSampleRate

            val pieces = if (cleanText.length <= 200) listOf(cleanText)
                         else splitForLowRam(cleanText)

            for (piece in pieces) {
                if (piece.isBlank() || outputFailed) continue

                val genConfig = GenerationConfig(
                    sid = 0, speed = safeSpeed, silenceScale = 0.05f
                )

                val audio: GeneratedAudio = engine.generateWithConfigAndCallback(
                    text = piece, config = genConfig
                ) { samples ->
                    if (samples.isEmpty()) 1
                    else {
                        totalSamples += samples.size
                        val processed = if (abs(safePitch - 1.0f) < 0.01f) samples
                                        else resamplePitch(samples, safePitch)
                        val ok = emitFloatSamples(processed, emit)
                        if (ok) { sentAnyAudio = true; 1 }
                        else { outputFailed = true; 0 }
                    }
                }

                if (audio.sampleRate > 0) {
                    resultSampleRate = audio.sampleRate
                    nativeSampleRate = audio.sampleRate
                }
                if (outputFailed) break
            }

            if (sentAnyAudio && !outputFailed) {
                runCatching {
                    VoiceManager(context).markTested(resultSampleRate, totalSamples)
                }
                true
            } else false
        } catch (error: Throwable) {
            Log.e(TAG, "Synthesize gagal", error)
            false
        }
    }

    fun sampleRate(): Int = nativeSampleRate

    private fun findConfigFile(directory: File): File? {
        val candidates = listOf(
            File(directory, "${VoiceCatalog.MODEL_FILE}.json"),
            File(directory, "id_ID-news_tts-medium.onnx.json"),
            File(directory, "config.json")
        )
        return candidates.firstOrNull { it.isFile }
            ?: directory.listFiles()?.firstOrNull { it.isFile && it.name.endsWith(".onnx.json") }
    }

    private fun emitFloatSamples(samples: FloatArray, emit: (ByteArray) -> Boolean): Boolean {
        if (samples.isEmpty()) return true
        val maxChunk = 4096
        var offset = 0
        while (offset < samples.size) {
            val count = minOf(maxChunk, samples.size - offset)
            val pcm = ByteArray(count * 2)
            val buf = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until count) {
                val v = (samples[offset + i].coerceIn(-1f, 1f) * 32767f)
                    .roundToInt().coerceIn(-32768, 32767)
                buf.putShort(v.toShort())
            }
            if (!emit(pcm)) return false
            offset += count
        }
        return true
    }

    private fun splitForLowRam(text: String): List<String> {
        val sentences = text.replace("\n", " ")
            .split(Regex("(?<=[.!?])\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
        val result = mutableListOf<String>()
        for (s in sentences.ifEmpty { listOf(text) }) {
            if (s.length <= 150) result.add(s)
            else result.addAll(splitLong(s, 150))
        }
        return result
    }

    private fun splitLong(text: String, max: Int): List<String> {
        val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        for (w in words) {
            if (sb.isNotEmpty() && sb.length + 1 + w.length > max) {
                result.add(sb.toString()); sb.clear()
            }
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(w)
            if (sb.length >= max) { result.add(sb.toString()); sb.clear() }
        }
        if (sb.isNotEmpty()) result.add(sb.toString())
        return result
    }

    private fun resamplePitch(input: FloatArray, pitch: Float): FloatArray {
        if (input.isEmpty()) return input
        val len = (input.size / pitch).roundToInt().coerceAtLeast(1)
        return FloatArray(len) { i ->
            val pos = i * pitch
            val l = pos.toInt().coerceIn(0, input.lastIndex)
            val r = (l + 1).coerceIn(0, input.lastIndex)
            val f = pos - l
            input[l] * (1f - f) + input[r] * f
        }
    }

    @Synchronized
    fun unload() {
        runCatching { tts?.free() }
        tts = null
        loadedId = null
        warmedUp = false
    }

    companion object { private const val TAG = "PLA_TTS" }
}