package com.pla.tts

import android.content.Context
import android.util.Log
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.json.JSONObject
import java.nio.FloatBuffer
import java.nio.LongBuffer

class TtsEngine(private val ctx: Context) {
    private var session: OrtSession? = null
    private var env: OrtEnvironment? = null
    private var loadedId: String? = null
    private var engineType: EngineType = EngineType.PIPER
    private var sampleRate = 22050
    private var piperMap: Map<String, IntArray> = emptyMap()
    private var mmsTokens: Map<String, Int> = emptyMap()
    private var noiseScale = 0.667f; private var lengthScale = 1.0f; private var noiseW = 0.8f
    private val vm = VoiceManager(ctx)
    private val settings = PlaSettings(ctx)
    private val normalizer = TextNormalizer(EmojiReader(ctx), settings)

    @Synchronized fun load(id: String): Boolean {
        if (loadedId == id && session != null) return true
        unload()
        val entry = VoiceCatalog.findById(id) ?: return false
        if (!vm.isInstalled(id)) return false
        return try {
            env = OrtEnvironment.getEnvironment()
            val d = vm.voiceDir(id)
            engineType = entry.engine; sampleRate = entry.sampleRate
            if (entry.engine == EngineType.PIPER) {
                val cfg = JSONObject(File(d, "config.json").readText())
                val mapObj = cfg.optJSONObject("phoneme_id_map")
                val map = HashMap<String, IntArray>()
                if (mapObj != null) for (k in mapObj.keys()) { val a = mapObj.getJSONArray(k); map[k] = IntArray(a.length()) { a.getInt(it) } }
                piperMap = map
                val inf = cfg.optJSONObject("inference")
                if (inf != null) { noiseScale = inf.optDouble("noise_scale", 0.667).toFloat(); lengthScale = inf.optDouble("length_scale", 1.0).toFloat(); noiseW = inf.optDouble("noise_w", 0.8).toFloat() }
                sampleRate = cfg.optJSONObject("audio")?.optInt("sample_rate", 22050) ?: 22050
            } else {
                val tokens = HashMap<String, Int>()
                File(d, "tokens.txt").readLines().forEach { line -> val parts = line.trim().split(" "); if (parts.size >= 2) tokens[parts[0]] = parts[1].toIntOrNull() ?: 0 }
                mmsTokens = tokens
            }
            session = env!!.createSession(File(d, "model.onnx").absolutePath, OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) })
            loadedId = id; Log.i("TtsEngine", "Loaded $id (${entry.engine}) sr=$sampleRate"); true
        } catch (t: Throwable) { Log.e("TtsEngine", "Load fail: ${t.message}"); unload(); false }
    }

    @Synchronized fun unload() { session?.close(); session = null; loadedId = null }
    fun isLoaded() = session != null
    fun sampleRate() = sampleRate

    fun synthesize(text: String): ShortArray {
        val s = session ?: return ShortArray(0)
        val norm = normalizer.normalize(text)
        if (norm.isBlank()) return ShortArray(0)
        return try {
            val sentences = splitSentences(norm)
            var total = 0; val chunks = ArrayList<ShortArray>()
            for (sent in sentences) {
                if (sent.isBlank()) continue
                val pcm = if (engineType == EngineType.PIPER) synthPiper(s, sent) else synthMms(s, sent)
                if (pcm.isNotEmpty()) { chunks.add(pcm); total += pcm.size }
            }
            if (chunks.isEmpty()) return ShortArray(0)
            val result = ShortArray(total); var off = 0
            for (c in chunks) { System.arraycopy(c, 0, result, off, c.size); off += c.size }
            applyVolume(result, settings.volume)
        } catch (t: Throwable) { Log.e("TtsEngine", "Synth fail: ${t.message}"); ShortArray(0) }
    }

    private fun synthPiper(s: OrtSession, text: String): ShortArray {
        val ids = ArrayList<Long>()
        piperMap["^"]?.firstOrNull()?.let { ids.add(it.toLong()) }
        val lower = text.lowercase(); var i = 0
        while (i < lower.length) {
            val c = lower[i]
            if (c.isWhitespace()) { piperMap[" "]?.firstOrNull()?.let { ids.add(it.toLong()) }; i++; continue }
            if (i + 1 < lower.length) { val two = lower.substring(i, i + 2); val ipa = when (two) { "ng" -> "ŋ"; "ny" -> "ɲ"; "sy" -> "ʃ"; "kh" -> "x"; else -> null }; if (ipa != null) { piperMap[ipa]?.firstOrNull()?.let { ids.add(it.toLong()) }; i += 2; continue } }
            val ipa = when (c) { 'a'->"a";'b'->"b";'c'->"tʃ";'d'->"d";'e'->"e";'f'->"f";'g'->"ɡ";'h'->"h";'i'->"i";'j'->"dʒ";'k'->"k";'l'->"l";'m'->"m";'n'->"n";'o'->"o";'p'->"p";'q'->"k";'r'->"r";'s'->"s";'t'->"t";'u'->"u";'v'->"v";'w'->"w";'x'->"ks";'y'->"j";'z'->"z";','->",";'.'->".";'?'->"?";'!'->"!";else->null }
            if (ipa != null) { for (ch in ipa) piperMap[ch.toString()]?.firstOrNull()?.let { ids.add(it.toLong()) } }
            i++
        }
        piperMap["$"]?.firstOrNull()?.let { ids.add(it.toLong()) }
        if (ids.size <= 2) return ShortArray(0)
        val len = ids.size.toLong()
        val inputT = OnnxTensor.createTensor(env, LongBuffer.wrap(ids.toLongArray()), longArrayOf(1, len))
        val lenT = OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(len)), longArrayOf(1))
        val scalesT = OnnxTensor.createTensor(env, FloatBuffer.wrap(floatArrayOf(noiseScale, lengthScale / settings.speed.coerceIn(0.5f, 2f), noiseW)), longArrayOf(3))
        val result = s.run(mapOf("input" to inputT, "input_lengths" to lenT, "scales" to scalesT))
        val fa = extractFloat(result[0].value)
        inputT.close(); lenT.close(); scalesT.close(); result.close()
        return toShort(fa)
    }

    private fun synthMms(s: OrtSession, text: String): ShortArray {
        val chars = text.lowercase().toCharArray()
        val ids = ArrayList<Long>()
        // add_blank=true: insert blank (id=0) between each token
        for (c in chars) {
            val tok = mmsTokens[c.toString()] ?: mmsTokens[c.uppercase()] ?: continue
            ids.add(0L); ids.add(tok.toLong())
        }
        ids.add(0L)
        if (ids.size <= 2) return ShortArray(0)
        val len = ids.size.toLong()
        val xT = OnnxTensor.createTensor(env, LongBuffer.wrap(ids.toLongArray()), longArrayOf(1, len))
        val xlT = OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(len)), longArrayOf(1))
        val nsT = OnnxTensor.createTensor(env, FloatBuffer.wrap(floatArrayOf(0.667f)), longArrayOf(1))
        val lsT = OnnxTensor.createTensor(env, FloatBuffer.wrap(floatArrayOf(1.0f / settings.speed.coerceIn(0.5f, 2f))), longArrayOf(1))
        val nwT = OnnxTensor.createTensor(env, FloatBuffer.wrap(floatArrayOf(0.8f)), longArrayOf(1))
        val result = s.run(mapOf("x" to xT, "x_length" to xlT, "noise_scale" to nsT, "length_scale" to lsT, "noise_scale_w" to nwT))
        val fa = extractFloat(result[0].value)
        xT.close(); xlT.close(); nsT.close(); lsT.close(); nwT.close(); result.close()
        return toShort(fa)
    }

    private fun extractFloat(out: Any?): FloatArray = when (out) {
        is Array<*> -> { val a = out[0]; if (a is FloatArray) a else (a as Array<*>)[0] as FloatArray }
        is FloatArray -> out
        else -> FloatArray(0)
    }

    private fun toShort(fa: FloatArray): ShortArray = ShortArray(fa.size) { (fa[it] * 32767f).toInt().coerceIn(-32768, 32767).toShort() }

    private fun applyVolume(pcm: ShortArray, vol: Float): ShortArray {
        if (vol == 1f) return pcm
        val v = vol.coerceIn(0f, 2f)
        return ShortArray(pcm.size) { (pcm[it] * v).toInt().coerceIn(-32768, 32767).toShort() }
    }

    private fun splitSentences(t: String): List<String> {
        val r = mutableListOf<String>(); val sb = StringBuilder()
        for (c in t) { sb.append(c); if (c in ".!?\n") { val s = sb.toString().trim(); if (s.isNotEmpty()) r.add(s); sb.clear() } }
        val rem = sb.toString().trim(); if (rem.isNotEmpty()) r.add(rem)
        return r.ifEmpty { listOf(t) }
    }
}