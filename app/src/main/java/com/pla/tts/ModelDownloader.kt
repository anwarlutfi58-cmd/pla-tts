package com.pla.tts

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Unduh model + config dari URL dengan dukungan resume, progress, dan cancel.
 */
class ModelDownloader(private val ctx: Context) {

    @Volatile private var cancelled = false

    fun cancel() { cancelled = true }

    data class Progress(val bytesDownloaded: Long, val totalBytes: Long, val speedBps: Long) {
        val percent: Int get() = if (totalBytes <= 0) 0 else ((bytesDownloaded * 100) / totalBytes).toInt()
    }

    sealed class Result {
        data class Success(val modelFile: File, val configFile: File, val usedUrl: String) : Result()
        data class Failure(val message: String, val cause: Throwable? = null) : Result()
        object Cancelled : Result()
    }

    /**
     * Coba setiap URL di [urls] berurutan. Yang pertama sukses, dipakai.
     * Kalau semua gagal, kembalikan Failure dengan pesan gabungan.
     */
    suspend fun downloadFromCandidates(
        urls: List<String>,
        targetModelFile: File,
        targetConfigFile: File,
        onProgress: (Progress) -> Unit
    ): Result = withContext(Dispatchers.IO) {
        cancelled = false
        val errors = mutableListOf<String>()

        for (url in urls) {
            if (cancelled) return@withContext Result.Cancelled
            val configUrl = VoiceConfig.configUrlFor(url)
            try {
                downloadOne(url, targetModelFile, onProgress)
                if (cancelled) return@withContext Result.Cancelled
                downloadOne(configUrl, targetConfigFile, onProgress)
                if (cancelled) return@withContext Result.Cancelled
                return@withContext Result.Success(targetModelFile, targetConfigFile, url)
            } catch (t: Throwable) {
                errors.add("$url → ${t.message}")
                targetModelFile.delete()
                targetConfigFile.delete()
            }
        }

        Result.Failure(
            "Semua URL gagal. Periksa koneksi internet atau tempel URL kustom.\n\n" +
                errors.joinToString("\n")
        )
    }

    suspend fun downloadFromCustomUrl(
        modelUrl: String,
        targetModelFile: File,
        targetConfigFile: File,
        onProgress: (Progress) -> Unit
    ): Result = withContext(Dispatchers.IO) {
        cancelled = false
        try {
            downloadOne(modelUrl, targetModelFile, onProgress)
            downloadOne(VoiceConfig.configUrlFor(modelUrl), targetConfigFile, onProgress)
            Result.Success(targetModelFile, targetConfigFile, modelUrl)
        } catch (t: Throwable) {
            targetModelFile.delete()
            targetConfigFile.delete()
            Result.Failure("Gagal unduh dari URL kustom: ${t.message}", t)
        }
    }

    private fun downloadOne(urlStr: String, target: File, onProgress: (Progress) -> Unit) {
        val existing = if (target.exists()) target.length() else 0L
        val connection = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "PLA-TTS/1.0 (Android)")
            if (existing > 0) setRequestProperty("Range", "bytes=$existing-")
        }

        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw RuntimeException("HTTP $code")
            }

            val contentLength = connection.contentLengthLong
            val total = if (code == 206) contentLength + existing else contentLength
            var downloaded = if (code == 206) existing else 0L

            target.parentFile?.mkdirs()
            val append = (code == 206)

            connection.inputStream.use { input ->
                FileOutputStream(target, append).use { output ->
                    val buf = ByteArray(64 * 1024)
                    var lastEmit = 0L
                    var startTime = SystemClock.elapsedRealtime()
                    var startBytes = downloaded
                    while (true) {
                        if (cancelled) throw RuntimeException("Dibatalkan")
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        downloaded += n
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastEmit > 150) {
                            val elapsed = (now - startTime).coerceAtLeast(1)
                            val speed = ((downloaded - startBytes) * 1000L / elapsed)
                            onProgress(Progress(downloaded, total, speed))
                            lastEmit = now
                        }
                    }
                    onProgress(Progress(downloaded, total, 0))
                }
            }

            if (total > 0 && downloaded < total) {
                throw RuntimeException("Unduhan tidak lengkap ($downloaded/$total byte)")
            }
        } finally {
            connection.disconnect()
        }
    }
}