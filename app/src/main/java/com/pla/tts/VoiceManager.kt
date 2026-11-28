package com.pla.tts

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

class VoiceManager(private val ctx: Context) {
    private val dir get() = File(ctx.filesDir, "voices").apply { mkdirs() }
    fun voiceDir(id: String) = File(dir, id)
    fun isInstalled(id: String): Boolean {
        val e = VoiceCatalog.findById(id) ?: return false
        val d = voiceDir(id)
        if (!File(d, "model.onnx").exists() || File(d, "model.onnx").length() < 1024) return false
        return when (e.engine) {
            EngineType.PIPER -> File(d, "config.json").exists()
            EngineType.MMS -> File(d, "tokens.txt").exists()
        }
    }
    fun installedVoices() = VoiceCatalog.voices.filter { isInstalled(it.id) }
    fun deleteVoice(id: String) { voiceDir(id).deleteRecursively() }

    suspend fun download(id: String, onProgress: (Int) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val e = VoiceCatalog.findById(id) ?: return@withContext false
        val d = voiceDir(id).apply { mkdirs() }
        try {
            dl(e.modelUrl, File(d, "model.onnx")) { onProgress(it * 80 / 100) }
            if (e.configUrl != null) dl(e.configUrl, File(d, "config.json")) {}
            if (e.tokensUrl != null) dl(e.tokensUrl, File(d, "tokens.txt")) {}
            onProgress(100); isInstalled(id)
        } catch (ex: Exception) { Log.e("VM", "dl fail: ${ex.message}"); d.deleteRecursively(); false }
    }

    private fun dl(urlStr: String, target: File, onP: (Int) -> Unit) {
        var cur = urlStr; var redir = 0; var conn: HttpURLConnection
        while (true) {
            conn = (URL(cur).openConnection() as HttpURLConnection).apply { connectTimeout = 30000; readTimeout = 60000; instanceFollowRedirects = false; setRequestProperty("User-Agent", "PlaTTS/2.0") }
            val code = conn.responseCode
            if (code in listOf(301, 302, 307, 308)) { val loc = conn.getHeaderField("Location") ?: throw RuntimeException("No Location"); cur = if (loc.startsWith("/")) "https://huggingface.co$loc" else loc; conn.disconnect(); if (++redir > 8) throw RuntimeException("Too many redirects"); continue }
            break
        }
        try {
            if (conn.responseCode !in 200..299) throw RuntimeException("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong; var got = 0L; target.parentFile?.mkdirs()
            conn.inputStream.buffered().use { inp -> FileOutputStream(target).use { out -> val buf = ByteArray(65536); while (true) { val n = inp.read(buf); if (n < 0) break; out.write(buf, 0, n); got += n; if (total > 0) onP((got * 100 / total).toInt()) } } }
        } finally { conn.disconnect() }
    }
}