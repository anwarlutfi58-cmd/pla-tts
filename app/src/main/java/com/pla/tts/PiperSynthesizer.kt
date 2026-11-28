package com.pla.tts

import android.content.Context
import android.util.Log
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.json.JSONObject
import java.nio.FloatBuffer
import java.nio.LongBuffer

class PiperSynthesizer(private val ctx: Context) : Synthesizer {
    private var session: OrtSession? = null
    private var env: OrtEnvironment? = null
    private var tokensMap: Map<String, IntArray> = emptyMap()
    private var ready = false
    private val modelManager = ModelManager(ctx)
    private var g2p: PiperG2P? = null
    private var noiseScale = 0.667f; private var lengthScale = 1.0f; private var noiseW = 0.8f

    init { reload() }

    @Synchronized fun reload() {
        try {
            if (!modelManager.isModelReady()) { Log.e("PiperSynth", "Model belum ada"); return }
            env = OrtEnvironment.getEnvironment()
            val cfg = JSONObject(modelManager.configFile.readText())
            val mapObj = cfg.optJSONObject("phoneme_id_map")
            val map = HashMap<String, IntArray>()
            if (mapObj != null) for (key in mapObj.keys()) { val a = mapObj.getJSONArray(key); map[key] = IntArray(a.length()) { a.getInt(it) } }
            tokensMap = map; g2p = PiperG2P(tokensMap)
            val inf = cfg.optJSONObject("inference")
            if (inf != null) { noiseScale = inf.optDouble("noise_scale", 0.667).toFloat(); lengthScale = inf.optDouble("length_scale", 1.0).toFloat(); noiseW = inf.optDouble("noise_w", 0.8).toFloat() }
            session = env!!.createSession(modelManager.modelFile.absolutePath, OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) })
            ready = true; Log.i("PiperSynth", "Model loaded OK")
        } catch (t: Throwable) { Log.e("PiperSynth", "Load fail: ${t.message}"); ready = false }
    }

    override fun synthesize(tokens: List<String>): ShortArray {
        if (!ready || tokens.isEmpty()) return ShortArray(0)
        return try { synthOnce(tokens.joinToString(" ")) } catch (t: Throwable) { Log.e("PiperSynth", "Synth fail: ${t.message}"); ShortArray(0) }
    }

    private fun synthOnce(text: String): ShortArray {
        val ids = g2p?.textToPhonemeIds(text) ?: return ShortArray(0)
        if (ids.size <= 2) return ShortArray(0)
        val len = ids.size.toLong()
        val inputT = OnnxTensor.createTensor(env, LongBuffer.wrap(ids), longArrayOf(1, len))
        val lenT = OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(len)), longArrayOf(1))
        val scalesT = OnnxTensor.createTensor(env, FloatBuffer.wrap(floatArrayOf(noiseScale, lengthScale, noiseW)), longArrayOf(3))
        val result = session!!.run(mapOf("input" to inputT, "input_lengths" to lenT, "scales" to scalesT))
        val out = result[0].value
        val floatArr: FloatArray = when (out) { is Array<*> -> { val a = out[0]; if (a is FloatArray) a else (a as Array<*>)[0] as FloatArray }; is FloatArray -> out; else -> throw IllegalStateException("Unexpected output") }
        inputT.close(); lenT.close(); scalesT.close(); result.close()
        return ShortArray(floatArr.size) { (floatArr[it] * 32767f).toInt().coerceIn(-32768, 32767).toShort() }
    }
}