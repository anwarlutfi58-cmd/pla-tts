package com.pla.tts

import android.content.Context
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream

object VoiceInstaller {
    val running = AtomicBoolean(false)

    fun install(
        context: Context,
        progress: (Int, String) -> Unit
    ) {
        val vm = VoiceManager(context)

        if (vm.isInstalled(VoiceCatalog.INDONESIA_ID)) {
            progress(100, "Suara sudah terpasang.")
            return
        }

        val staging = File(context.cacheDir, "voice-install-staging")
        val archive = File(context.cacheDir, "indonesia.tar.bz2")

        staging.deleteRecursively()
        archive.delete()
        staging.mkdirs()

        try {
            download(VoiceCatalog.PACKAGE_URL, archive, progress)
            progress(-1, "Membuka paket suara…")
            extract(archive, staging)

            val extracted = File(
                staging,
                VoiceCatalog.PACKAGE_DIRECTORY
            )

            require(File(extracted, VoiceCatalog.MODEL_FILE).isFile) {
                "File model tidak ditemukan dalam paket."
            }

            require(File(extracted, "tokens.txt").isFile) {
                "tokens.txt tidak ditemukan."
            }

            listOf(
                "phontab",
                "phonindex",
                "phondata",
                "intonations"
            ).forEach {
                require(
                    File(extracted, "espeak-ng-data/$it").isFile
                ) {
                    "Data pelafalan eSpeak tidak lengkap: $it"
                }
            }

            vm.root.mkdirs()
            vm.voiceDirectory.deleteRecursively()

            if (!extracted.renameTo(vm.voiceDirectory)) {
                extracted.copyRecursively(
                    vm.voiceDirectory,
                    overwrite = true
                )
            }

            require(vm.modelFile.isFile && vm.tokensFile.isFile) {
                "Pemasangan model gagal."
            }

            progress(100, "Paket suara lengkap terpasang.")
        } finally {
            archive.delete()
            staging.deleteRecursively()
        }
    }

    private fun download(
        address: String,
        target: File,
        progress: (Int, String) -> Unit
    ) {
        var current = address
        var redirects = 0

        while (true) {
            val connection =
                URL(current).openConnection() as HttpURLConnection

            connection.instanceFollowRedirects = false
            connection.connectTimeout = 30_000
            connection.readTimeout = 60_000
            connection.setRequestProperty("User-Agent", "PlaTTS/3.0")

            val code = connection.responseCode

            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = connection.getHeaderField("Location")
                    ?: error("Redirect tanpa alamat tujuan.")

                connection.disconnect()
                current = URL(URL(current), location).toString()

                require(++redirects <= 10) {
                    "Terlalu banyak redirect."
                }
                continue
            }

            if (code !in 200..299) {
                connection.disconnect()
                error("Server mengembalikan HTTP $code.")
            }

            val total = connection.contentLengthLong
            var received = 0L
            var lastPercent = -1

            connection.inputStream.buffered().use { input ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(64 * 1024)

                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break

                        output.write(buffer, 0, count)
                        received += count

                        val percent = if (total > 0) {
                            ((received * 100) / total)
                                .toInt()
                                .coerceIn(0, 100)
                        } else {
                            -1
                        }

                        if (percent != lastPercent) {
                            lastPercent = percent
                            progress(
                                percent,
                                if (total > 0) {
                                    "Mengunduh suara: $percent%"
                                } else {
                                    "Mengunduh suara: " +
                                        "${received / 1_000_000} MB"
                                }
                            )
                        }
                    }
                }
            }

            connection.disconnect()
            require(target.length() > 1_000_000L) {
                "File unduhan terlalu kecil atau terputus."
            }
            return
        }
    }

    private fun extract(archive: File, destination: File) {
        val canonicalRoot = destination.canonicalPath + File.separator

        BufferedInputStream(archive.inputStream()).use { fileInput ->
            BZip2CompressorInputStream(fileInput).use { bzInput ->
                TarArchiveInputStream(bzInput).use { tar ->
                    var entry = tar.nextTarEntry

                    while (entry != null) {
                        val output = File(destination, entry.name)

                        require(
                            output.canonicalPath.startsWith(canonicalRoot)
                        ) {
                            "Path arsip tidak aman."
                        }

                        if (entry.isDirectory) {
                            output.mkdirs()
                        } else {
                            output.parentFile?.mkdirs()
                            FileOutputStream(output).use { tar.copyTo(it) }
                        }

                        entry = tar.nextTarEntry
                    }
                }
            }
        }
    }
}