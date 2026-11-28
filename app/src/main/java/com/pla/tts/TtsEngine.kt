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

class TtsEngine(private val ctx: Context) {
    private var session: OrtSession? = null
    private var env: OrtEnvironment? = null
    private var loadedId: String? = null
    private var engineType = EngineType.PIPER
    private var sr = 22050
    private var piperMap: Map<String, IntArray> = emptyMap()
    private var mmsTokens: Map<String, Int> = emptyMap()
    private var noiseScale = 0.667f; private var lengthScale = 1.0f; private var noiseW = 0.8f
    private val vm = VoiceManager(ctx)
    private val settings = PlaSettings(ctx)
    private val normalizer = TextNormalizer(EmojiReader(ctx), settings)

    @Synchronized fun load(id: String): Boolean {
        if (loadedId == id && session != null) return true
        unload()
        val entry = VoiceCatalog.findById(id) ?: run { Log.e("TtsEngine", "voice not found: $id"); return false }
        if (!vm.isInstalled(id)) { Log.e("TtsEngine", "not installed: $id"); return false }
        return try {
            env = OrtEnvironment.getEnvironment(); val d = vm.voiceDir(id)
            engineType = entry.engine; sr = entry.sampleRate
            if (entry.engine == EngineType.PIPER) {
                val cfg = JSONObject(File(d, "config.json").readText())
                val mo = cfg.optJSONObject("phoneme_id_map"); val map = HashMap<String, IntArray>()
                if (mo != null) for (k in mo.keys()) { val a = mo.getJSONArray(k); map[k] = IntArray(a.length()) { a.getInt(it) } }
                piperMap = map
                val inf = cfg.optJSONObject("inference")
                if (inf != null) { noiseScale = inf.optDouble("noise_scale", 0.667).toFloat(); lengthScale = inf.optDouble("length_scale", 1.0).toFloat(); noiseW = inf.optDouble("noise_w", 0.8).toFloat() }
                sr = cfg.optJSONObject("audio")?.optInt("sample_rate", 22050) ?: 22050
                Log.i("TtsEngine", "PIPER loaded, ${map.size} phonemes, sr=$sr")
            } else {
                val tok = HashMap<String, Int>()
                File(d, "tokens.txt").readLines().forEach { l -> val p = l.trim().split(" "); if (p.size >= 2) tok[p[0]] = p[1].toIntOrNull() ?: 0 }
                mmsTokens = tok
                Log.i("TtsEngine", "MMS loaded, ${tok.size} tokens, sr=$sr")
            }
            val modelFile = File(d, "model.onnx")
            Log.i("TtsEngine", "loading ONNX: ${modelFile.absolutePath} (${modelFile.length()/1024/1024}MB)")
            session = env!!.createSession(modelFile.absolutePath, OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) })
            loadedId = id; Log.i("TtsEngine", "session created OK"); true
        } catch (t: Throwable) { Log.e("TtsEngine", "Load fail: ${t.message}", t); unload(); false }
    }

    @Synchronized fun unload() { try { session?.close() } catch (_: Throwable) {}; session = null; loadedId = null }
    fun isLoaded() = session != null
    fun sampleRate() = sr

    fun synthesize(text: String): ShortArray {
        val s = session ?: run { Log.e("TtsEngine", "no session"); return ShortArray(0) }
        val norm = normalizer.normalize(text); if (norm.isBlank()) return ShortArray(0)
        return try {
            val sentences = splitSentences(norm); var total = 0; val chunks = ArrayList<ShortArray>()
            for (sent in sentences) {
                if (sent.isBlank()) continue
                val t0 = System.currentTimeMillis()
                val pcm = if (engineType == EngineType.PIPER) synthPiper(s, sent) else synthMms(s, sent)
                Log.i("TtsEngine", "synth '${sent.take(20)}' → ${pcm.size} samples in ${System.currentTimeMillis()-t0}ms")
                if (pcm.isNotEmpty()) { chunks.add(pcm); total += pcm.size }
            }
            if (chunks.isEmpty()) return ShortArray(0)
            val result = ShortArray(total); var off = 0; for (c in chunks) { System.arraycopy(c, 0, result, off, c.size); off += c.size }
            applyVol(result, settings.volume)
        } catch (t: Throwable) { Log.e("TtsEngine", "Synth fail: ${t.message}", t); ShortArray(0) }
    }

    private fun synthPiper(s: OrtSession, text: String): ShortArray {
        val ids = ArrayList<Long>(); piperMap["^"]?.firstOrNull()?.let { ids.add(it.toLong()) }
        val lower = text.lowercase(); var i = 0
        while (i < lower.length) {
            val c = lower[i]
            if (c.isWhitespace()) { piperMap[" "]?.firstOrNull()?.let { ids.add(it.toLong()) }; i++; continue }
            if (i + 1 < lower.length) { val two = lower.substring(i, i + 2); val ipa = when (two) { "ng" -> "ŋ"; "ny" -> "ɲ"; "sy" -> "ʃ"; "kh" -> "x"; else -> null }; if (ipa != null) { piperMap[ipa]?.firstOrNull()?.let { ids.add(it.toLong()) }; i += 2; continue } }
            val ipa = when (c) { 'a'->"a";'b'->"b";'c'->"tʃ";'d'->"d";'e'->"e";'f'->"f";'g'->"ɡ";'h'->"h";'i'->"i";'j'->"dʒ";'k'->"k";'l'->"l";'m'->"m";'n'->"n";'o'->"o";'p'->"p";'q'->"k";'r'->"r";'s'->"s";'t'->"t";'u'->"u";'v'->"v";'w'->"w";'x'->"ks";'y'->"j";'z'->"z";','->",";'.'->".";'?'->"?";'!'->"!";else->null }
            if (ipa != null) for (ch in ipa) piperMap[ch.toString()]?.firstOrNull()?.let { ids.add(it.toLong()) }
            i++
        }
        piperMap["$"]?.firstOrNull()?.let { ids.add(it.toLong()) }
        if (ids.size <= 2) { Log.w("TtsEngine", "too few ids: ${ids.size}"); return ShortArray(0) }
        val len = ids.size.toLong()
        val iT = OnnxTensor.createTensor(env, LongBuffer.wrap(ids.toLongArray()), longArrayOf(1, len))
        val lT = OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(len)), longArrayOf(1))
        val sT = OnnxTensor.createTensor(env, FloatBuffer.wrap(floatArrayOf(noiseScale, lengthScale / settings.speed.coerceIn(0.5f, 2f), noiseW)), longArrayOf(3))
        val res = s.run(mapOf("input" to iT, "input_lengths" to lT, "scales" to sT))
        val fa = extractFloat(res[0].value)
        iT.close(); lT.close(); sT.close(); res.close()
        return toShort(fa)
    }

    private fun synthMms(s: OrtSession, text: String): ShortArray {
        val ids = ArrayList<Long>()
        for (c in text.lowercase()) { val tok = mmsTokens[c.toString()] ?: mmsTokens[c.uppercase()] ?: continue; ids.add(0L); ids.add(tok.toLong()) }
        ids.add(0L); if (ids.size <= 2) return ShortArray(0)
        val len = ids.size.toLong()
        val xT = OnnxTensor.createTensor(env, LongBuffer.wrap(ids.toLongArray()), longArrayOf(1, len))
        val xlT = OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(len)), longArrayOf(1))
        val nsT = OnnxTensor.createTensor(env, FloatBuffer.wrap(floatArrayOf(0.667f)), longArrayOf(1))
        val lsT = OnnxTensor.createTensor(env, FloatBuffer.wrap(floatArrayOf(1.0f / settings.speed.coerceIn(0.5f, 2f))), longArrayOf(1))
        val nwT = OnnxTensor.createTensor(env, FloatBuffer.wrap(floatArrayOf(0.8f)), longArrayOf(1))
        val res = s.run(mapOf("x" to xT, "x_length" to xlT, "noise_scale" to nsT, "length_scale" to lsT, "noise_scale_w" to nwT))
        val fa = extractFloat(res[0].value); xT.close(); xlT.close(); nsT.close(); lsT.close(); nwT.close(); res.close(); return toShort(fa)
    }

    private fun extractFloat(out: Any?): FloatArray = when (out) { is Array<*> -> { val a = out[0]; if (a is FloatArray) a else (a as Array<*>)[0] as FloatArray }; is FloatArray -> out; else -> { Log.e("TtsEngine", "unexpected output: ${out?.javaClass}"); FloatArray(0) } }
    private fun toShort(fa: FloatArray) = ShortArray(fa.size) { (fa[it] * 32767f).toInt().coerceIn(-32768, 32767).toShort() }
    private fun applyVol(pcm: ShortArray, vol: Float): ShortArray { if (vol == 1f) return pcm; val v = vol.coerceIn(0f, 2f); return ShortArray(pcm.size) { (pcm[it] * v).toInt().coerceIn(-32768, 32767).toShort() } }
    private fun splitSentences(t: String): List<String> { val r = mutableListOf<String>(); val sb = StringBuilder(); for (c in t) { sb.append(c); if (c in ".!?\n") { val s = sb.toString().trim(); if (s.isNotEmpty()) r.add(s); sb.clear() } }; val rem = sb.toString().trim(); if (rem.isNotEmpty()) r.add(rem); return r.ifEmpty { listOf(t) } }
}