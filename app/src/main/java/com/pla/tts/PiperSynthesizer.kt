package com.pla.tts

import android.content.Context
import android.util.Log
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.json.JSONObject
import java.nio.LongBuffer

class PiperSynthesizer(private val ctx: Context) : Synthesizer {

    private var session: OrtSession? = null
    private var env: OrtEnvironment? = null
    private var tokensMap: Map<String, Int> = emptyMap()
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
                return
            }
            env = OrtEnvironment.getEnvironment()
            
            // Baca vocab.json
            val jsonString = modelManager.configFile.readText()
            val jsonObj = JSONObject(jsonString)
            val map = HashMap<String, Int>()
            val keys = jsonObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                map[key] = jsonObj.getInt(key)
            }
            tokensMap = map

            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(2)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            }
            session = env!!.createSession(modelManager.modelFile.absolutePath, opts)
            ready = true
            Log.i(TAG, "Model MMS Indonesia berhasil dimuat")
        } catch (t: Throwable) {
            Log.w(TAG, "Gagal load model: ${t.message}", t)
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
            Log.w(TAG, "Sintesis gagal: ${t.message}")
            fallback.synthesize(tokens)
        }
    }

    private fun synthOnce(text: String): ShortArray {
        val ids = ArrayList<Long>()
        for (char in text) {
            val id = tokensMap[char.toString()] ?: tokensMap["<unk>"] ?: 0
            ids.add(id.toLong())
        }
        
        if (ids.isEmpty()) return ShortArray(0)
        
        // Tambahkan BOS dan EOS sesuai format MMS
        ids.add(0, tokensMap["<s>"]?.toLong() ?: 1L)
        ids.add(tokensMap["</s>"]?.toLong() ?: 2L)

        val len = ids.size.toLong()
        val inputIds = OnnxTensor.createTensor(env, LongBuffer.wrap(ids.toLongArray()), longArrayOf(1, len))
        val attentionMask = OnnxTensor.createTensor(env, LongBuffer.wrap(LongArray(ids.size) { 1L }), longArrayOf(1, len))

        val inputs = mapOf(
            "input_ids" to inputIds,
            "attention_mask" to attentionMask
        )
        
        val result = session!!.run(inputs)
        val out = result[0].value
        val floatArr: FloatArray = when (out) {
            is Array<*> -> (out[0] as Array<*>)[0] as FloatArray
            else -> throw IllegalStateException("Unexpected output")
        }

        inputIds.close(); attentionMask.close(); result.close()

        return ShortArray(floatArr.size) {
            (floatArr[it] * 32767f).toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    companion object { private const val TAG = "MmsSynthesizer" }
}

class DummyToneSynthesizer : Synthesizer {
    override fun synthesize(tokens: List<String>): ShortArray {
        if (tokens.isEmpty()) return ShortArray(0)
        val sr = 16000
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