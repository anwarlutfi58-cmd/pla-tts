package com.pla.tts

import android.content.Context
import android.util.Log
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.json.JSONObject
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer

/**
 * Wrapper inferensi Piper via ONNX Runtime.
 * Model dibaca dari filesDir/voices/ (hasil unduhan dalam app).
 * Kalau belum ada / gagal → fallback dummy tone (tidak crash).
 */
class PiperSynthesizer(private val ctx: Context) : Synthesizer {

    private var session: OrtSession? = null
    private var env: OrtEnvironment? = null
    private var g2p: PiperG2P? = null
    private var sampleRate: Int = 22050
    private var ready: Boolean = false
    private val fallback = DummyToneSynthesizer()
    private val modelManager = ModelManager(ctx)

    init {
        reload()
    }

    @Synchronized
    fun reload() {
        try {
            closeSession()
            if (!modelManager.isModelReady()) {
                ready = false
                Log.i(TAG, "Model belum tersedia, fallback aktif")
                return
            }
            env = OrtEnvironment.getEnvironment()
            val configJson = modelManager.configFile.readText()
            val phonemeMap = parsePhonemeMap(configJson)
            g2p = PiperG2P(phonemeMap)
            sampleRate = JSONObject(configJson).optJSONObject("audio")
                ?.optInt("sample_rate", 22050) ?: 22050

            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(2)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            }
            session = env!!.createSession(modelManager.modelFile.absolutePath, opts)
            ready = true
            Log.i(TAG, "Piper model loaded OK, sampleRate=$sampleRate")

            try { synthOnce("halo") } catch (_: Throwable) {}
        } catch (t: Throwable) {
            Log.w(TAG, "Gagal load model, fallback: ${t.message}", t)
            ready = false
            closeSession()
        }
    }

    private fun closeSession() {
        try { session?.close() } catch (_: Throwable) {}
        session = null
    }

    override fun synthesize(tokens: List<String>): ShortArray {
        if (!ready || tokens.isEmpty()) return fallback.synthesize(tokens)
        return try {
            synthOnce(tokens.joinToString(" "))
        } catch (t: Throwable) {
            Log.w(TAG, "Sintesis gagal, fallback: ${t.message}")
            fallback.synthesize(tokens)
        }
    }

    private fun synthOnce(text: String): ShortArray {
        val ids = g2p!!.textToPhonemeIds(text)
        if (ids.isEmpty()) return ShortArray(0)

        val len = ids.size.toLong()
        val inputTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(ids), longArrayOf(1, len))
        val lengthTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(len)), longArrayOf(1))
        val scales = floatArrayOf(0.667f, 1.0f, 0.8f)
        val scalesTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(scales), longArrayOf(3))

        val inputs = mapOf(
            "input" to inputTensor,
            "input_lengths" to lengthTensor,
            "scales" to scalesTensor
        )
        val result = session!!.run(inputs)
        val out = result[0].value
        val floatArr: FloatArray = when (out) {
            is Array<*> -> (out[0] as Array<*>)[0] as FloatArray
            else -> throw IllegalStateException("Unexpected output")
        }

        inputTensor.close(); lengthTensor.close(); scalesTensor.close(); result.close()

        return ShortArray(floatArr.size) {
            (floatArr[it] * 32767f).toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    private fun parsePhonemeMap(json: String): Map<String, IntArray> {
        val obj = JSONObject(json)
        val mapObj = obj.optJSONObject("phoneme_id_map") ?: return emptyMap()
        val result = HashMap<String, IntArray>()
        for (key in mapObj.keys()) {
            val arr = mapObj.getJSONArray(key)
            result[key] = IntArray(arr.length()) { arr.getInt(it) }
        }
        return result
    }

    companion object { private const val TAG = "PiperSynthesizer" }
}

class DummyToneSynthesizer : Synthesizer {
    override fun synthesize(tokens: List<String>): ShortArray {
        if (tokens.isEmpty()) return ShortArray(0)
        val sr = 22050
        val perToken = sr * 120 / 1000
        val out = ShortArray(tokens.size * perToken)
        var idx = 0
        for ((i, _) in tokens.withIndex()) {
            val freq = 180.0 + i * 5
            for (s in 0 until perToken) {
                val v = kotlin.math.sin(2.0 * Math.PI * freq * s / sr) * 0.2 * Short.MAX_VALUE
                out[idx++] = v.toInt().toShort()
            }
        }
        return out
    }
}