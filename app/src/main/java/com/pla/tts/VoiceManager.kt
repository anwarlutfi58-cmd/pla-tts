package com.pla.tts

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

class VoiceManager(private val ctx: Context) {

    private val voicesDir: File get() = File(ctx.filesDir, "voices").apply { mkdirs() }
    val espeakDir: File get() = File(ctx.filesDir, "espeak-ng-data")

    fun isEspeakReady(): Boolean = espeakDir.exists() && espeakDir.isDirectory &&
        (espeakDir.list()?.size ?: 0) > 5

    fun voiceDir(id: String): File = File(voicesDir, id)

    fun isVoiceInstalled(id: String): Boolean {
        val entry = VoiceCatalog.findById(id) ?: return false
        val dir = voiceDir(id)
        return File(dir, entry.modelFileName).exists() &&
            File(dir, entry.modelFileName).length() > 1024 &&
            File(dir, "tokens.txt").exists()
    }

    fun installedVoices(): List<VoiceEntry> = VoiceCatalog.voices.filter { isVoiceInstalled(it.id) }

    fun deleteVoice(id: String) {
        voiceDir(id).deleteRecursively()
    }

    fun getModelPath(id: String): String {
        val entry = VoiceCatalog.findById(id)!!
        return File(voiceDir(id), entry.modelFileName).absolutePath
    }

    fun getTokensPath(id: String): String = File(voiceDir(id), "tokens.txt").absolutePath

    suspend fun ensureEspeakData(onProgress: (Int) -> Unit): Boolean = withContext(Dispatchers.IO) {
        if (isEspeakReady()) return@withContext true
        try {
            val tmpFile = File(ctx.cacheDir, "espeak-ng-data.zip")
            downloadFile(VoiceCatalog.ESPEAK_DATA_URL, tmpFile) { p -> onProgress(p / 2) }
            espeakDir.mkdirs()
            ZipInputStream(tmpFile.inputStream().buffered()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name.removePrefix("espeak-ng-data/")
                    if (name.isNotEmpty()) {
                        val outFile = File(espeakDir, name)
                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos -> zis.copyTo(fos) }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            tmpFile.delete()
            onProgress(50)
            isEspeakReady()
        } catch (e: Exception) {
            Log.e("VoiceManager", "Gagal unduh espeak data: ${e.message}")
            false
        }
    }

    suspend fun downloadVoice(
        id: String,
        onProgress: (Int) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        val entry = VoiceCatalog.findById(id) ?: return@withContext false
        val dir = voiceDir(id).apply { mkdirs() }
        try {
            if (!isEspeakReady()) {
                val ok = ensureEspeakData { p -> onProgress(p) }
                if (!ok) return@withContext false
            }
            onProgress(50)
            downloadFile(entry.modelUrl, File(dir, entry.modelFileName)) { p ->
                onProgress(50 + p * 40 / 100)
            }
            downloadFile(entry.configUrl, File(dir, entry.configFileName)) { }
            downloadFile(entry.tokensUrl, File(dir, "tokens.txt")) { }
            onProgress(100)
            isVoiceInstalled(id)
        } catch (e: Exception) {
            Log.e("VoiceManager", "Gagal unduh voice $id: ${e.message}")
            dir.deleteRecursively()
            false
        }
    }

    private fun downloadFile(urlStr: String, target: File, onProgress: (Int) -> Unit) {
        var currentUrl = urlStr
        var redirects = 0
        var conn: HttpURLConnection
        while (true) {
            conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 30_000
                readTimeout = 60_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "PlaTTS/1.0 Android")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 307, 308)) {
                val loc = conn.getHeaderField("Location") ?: throw RuntimeException("Redirect tanpa Location")
                currentUrl = if (loc.startsWith("/")) "https://huggingface.co$loc" else loc
                conn.disconnect()
                if (++redirects > 8) throw RuntimeException("Terlalu banyak redirect")
                continue
            }
            break
        }
        try {
            if (conn.responseCode !in 200..299) throw RuntimeException("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong
            var downloaded = 0L
            target.parentFile?.mkdirs()
            conn.inputStream.buffered().use { input ->
                FileOutputStream(target).use { output ->
                    val buf = ByteArray(65536)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        downloaded += n
                        if (total > 0) onProgress((downloaded * 100 / total).toInt())
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
    }
}