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
    private var ready: Boolean = false
    private val modelManager = ModelManager(ctx)

    init {
        reload()
    }

    @Synchronized
    fun reload() {
        try {
            if (!modelManager.isModelReady()) {
                Log.e("PiperSynth", "Model file tidak ditemukan!")
                return
            }
            env = OrtEnvironment.getEnvironment()
            val configJson = modelManager.configFile.readText()
            val obj = JSONObject(configJson)
            val mapObj = obj.optJSONObject("phoneme_id_map")
            
            val map = HashMap<String, IntArray>()
            if (mapObj != null) {
                for (key in mapObj.keys()) {
                    val arr = mapObj.getJSONArray(key)
                    map[key] = IntArray(arr.length()) { arr.getInt(it) }
                }
            }
            tokensMap = map

            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(2)
            }
            session = env!!.createSession(modelManager.modelFile.absolutePath, opts)
            ready = true
            Log.i("PiperSynth", "Model Piper berhasil dimuat!")
        } catch (t: Throwable) {
            Log.e("PiperSynth", "Gagal load model: ${t.message}")
            ready = false
        }
    }

    override fun synthesize(tokens: List<String>): ShortArray {
        if (!ready || tokens.isEmpty()) return ShortArray(0)
        return try {
            synthOnce(tokens.joinToString(" "))
        } catch (t: Throwable) {
            Log.e("PiperSynth", "Gagal synthesis: ${t.message}")
            ShortArray(0)
        }
    }

    private fun synthOnce(text: String): ShortArray {
        // Ambil fonem (sederhana, hanya memecah huruf)
        val phonemes = ArrayList<String>()
        val lower = text.lowercase()
        for (char in lower) {
            if (tokensMap.containsKey(char.toString())) {
                phonemes.add(char.toString())
            } else if (char == ' ') {
                phonemes.add(" ")
            }
        }

        val ids = ArrayList<Long>()
        // BOS
        tokensMap["^"]?.firstOrNull()?.let { ids.add(it.toLong()) }
        for (p in phonemes) {
            tokensMap[p]?.firstOrNull()?.let { ids.add(it.toLong()) }
        }
        // EOS
        tokensMap["$"]?.firstOrNull()?.let { ids.add(it.toLong()) }

        if (ids.size <= 2) return ShortArray(0)

        val len = ids.size.toLong()
        val inputTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(ids.toLongArray()), longArrayOf(1, len))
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

        // Kembalikan sebagai audio
        return ShortArray(floatArr.size) {
            (floatArr[it] * 32767f).toInt().coerceIn(-32768, 32767).toShort()
        }
    }
}