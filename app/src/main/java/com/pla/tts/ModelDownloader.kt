package com.pla.tts

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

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
                errors.add("$url -> ${t.message}")
                targetModelFile.delete()
                targetConfigFile.delete()
            }
        }
        Result.Failure("Semua URL gagal.\n\n" + errors.joinToString("\n"))
    }

    suspend fun downloadFromCustomUrl(
        modelUrl: String,
        targetModelFile: File,
        targetConfigFile: File,
        onProgress: (Progress) -> Unit
    ): Result = withContext(Dispatchers.IO) {
        cancelled = false
        try {
            val cleanUrl = modelUrl.trim()
            downloadOne(cleanUrl, targetModelFile, onProgress)
            downloadOne(VoiceConfig.configUrlFor(cleanUrl), targetConfigFile, onProgress)
            Result.Success(targetModelFile, targetConfigFile, cleanUrl)
        } catch (t: Throwable) {
            targetModelFile.delete()
            targetConfigFile.delete()
            Result.Failure("Gagal unduh dari URL kustom: ${t.message}", t)
        }
    }

    private fun downloadOne(urlStr: String, target: File, onProgress: (Progress) -> Unit) {
        var currentUrl = urlStr
        var redirects = 0
        var connection: HttpURLConnection

        while (true) {
            connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = false 
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                setRequestProperty("Accept", "*/*")
            }

            val code = connection.responseCode
            if (code == 301 || code == 302 || code == 307 || code == 308) {
                val newUrl = connection.getHeaderField("Location")
                if (newUrl != null && redirects < 5) {
                    // INI PERBAIKANNYA: Jika link tidak diawali http, tambahkan domain HuggingFace
                    currentUrl = if (newUrl.startsWith("/")) {
                        "https://huggingface.co$newUrl"
                    } else {
                        newUrl
                    }
                    redirects++
                    connection.disconnect()
                    continue
                } else {
                    throw RuntimeException("Redirect gagal/terlalu banyak")
                }
            }
            break
        }

        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw RuntimeException("HTTP $code")
            }

            val contentLength = connection.contentLengthLong
            var downloaded = 0L

            target.parentFile?.mkdirs()
            connection.inputStream.use { input ->
                FileOutputStream(target, false).use { output ->
                    val buf = ByteArray(64 * 1024)
                    var lastEmit = 0L
                    var startTime = SystemClock.elapsedRealtime()
                    
                    while (true) {
                        if (cancelled) throw RuntimeException("Dibatalkan")
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        downloaded += n
                        
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastEmit > 150) {
                            val elapsed = (now - startTime).coerceAtLeast(1)
                            val speed = (downloaded * 1000L / elapsed)
                            onProgress(Progress(downloaded, contentLength, speed))
                            lastEmit = now
                        }
                    }
                    onProgress(Progress(downloaded, contentLength, 0))
                }
            }
        } finally {
            connection.disconnect()
        }
    }
}