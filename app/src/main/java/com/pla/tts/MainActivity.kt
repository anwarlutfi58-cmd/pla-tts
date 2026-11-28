package com.pla.tts

import android.app.Activity
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var input: EditText
    private lateinit var progress: ProgressBar
    private lateinit var downloadButton: Button
    private lateinit var testButton: Button
    private lateinit var settingsButton: Button

    private var tts: TextToSpeech? = null
    private val speaking = AtomicBoolean(false)
    private var destroyed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
        }

        val title = TextView(this).apply {
            text = "PLA TTS — Bahasa Indonesia"
            textSize = 24f
        }

        status = TextView(this).apply {
            textSize = 16f
            setPadding(0, dp(16), 0, dp(12))
        }

        progress = ProgressBar(
            this,
            null,
            android.R.attr.progressBarStyleHorizontal
        ).apply {
            max = 100
            isIndeterminate = false
        }

        downloadButton = Button(this).apply {
            text = "Unduh & Aktifkan Suara Indonesia"
            setOnClickListener { startDownload() }
        }

        input = EditText(this).apply {
            hint = "Teks untuk dicoba"
            setText("Halo, apa kabar? Ini suara Bahasa Indonesia dari PLA TTS.")
            minLines = 3
        }

        testButton = Button(this).apply {
            text = "Tes Suara PLA TTS"
            setOnClickListener { speakTest() }
        }

        settingsButton = Button(this).apply {
            text = "Buka Pengaturan TTS Android"
            setOnClickListener {
                try {
                    startActivity(Intent("com.android.settings.TTS_SETTINGS"))
                } catch (_: Exception) {
                    startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
                }
            }
        }

        listOf(
            title,
            status,
            progress,
            downloadButton,
            input,
            testButton,
            settingsButton
        ).forEach { root.addView(it) }

        setContentView(
            ScrollView(this).apply {
                addView(root)
            }
        )

        refreshStatus()
    }

    private fun refreshStatus(message: String? = null) {
        val vm = VoiceManager(this)
        val installed = vm.isInstalled(VoiceCatalog.INDONESIA_ID)
        val tested = vm.isTested(VoiceCatalog.INDONESIA_ID)

        status.text = message ?: when {
            tested ->
                "Suara Indonesia terpasang dan sudah pernah berhasil.\n" +
                    "Tekan Tes Suara PLA TTS."

            installed ->
                "Paket suara sudah terpasang.\n" +
                    "Tekan Tes Suara PLA TTS untuk menjalankan tes pertama."

            else ->
                "Suara belum terpasang.\n" +
                    "Tekan Unduh & Aktifkan Suara Indonesia."
        }

        downloadButton.isEnabled = !VoiceInstaller.running.get()
        testButton.isEnabled = installed &&
            !VoiceInstaller.running.get() &&
            !speaking.get()
    }

    private fun startDownload() {
        if (!VoiceInstaller.running.compareAndSet(false, true)) {
            toast("Pengunduhan sedang berjalan.")
            return
        }

        releaseTts()
        progress.progress = 0
        refreshStatus("Mengunduh paket suara lengkap…")

        Thread {
            val result = runCatching {
                VoiceInstaller.install(this) { percent, label ->
                    runOnUiThread {
                        if (!destroyed) {
                            progress.isIndeterminate = percent < 0
                            if (percent >= 0) progress.progress = percent
                            status.text = label
                        }
                    }
                }
            }

            runOnUiThread {
                VoiceInstaller.running.set(false)

                result.onSuccess {
                    PlaSettings(this).activeVoice = VoiceCatalog.INDONESIA_ID
                    refreshStatus(
                        "Paket lengkap terpasang.\n" +
                            "Menjalankan tes suara pertama…"
                    )
                    speakTest()
                }.onFailure { error ->
                    refreshStatus(
                        "Gagal memasang suara:\n" +
                            (error.message ?: error.javaClass.simpleName)
                    )
                }
            }
        }.start()
    }

    private fun speakTest() {
        if (!VoiceManager(this).hasFiles(VoiceCatalog.INDONESIA_ID)) {
            refreshStatus("Unduh suara terlebih dahulu.")
            return
        }

        if (!speaking.compareAndSet(false, true)) {
            toast("Tes suara sedang berjalan.")
            return
        }

        releaseTts()
        refreshStatus("Membuka mesin PLA TTS…")

        val created = TextToSpeech(
            applicationContext,
            { initStatus ->
                runOnUiThread {
                    if (destroyed) {
                        speaking.set(false)
                        return@runOnUiThread
                    }

                    if (initStatus != TextToSpeech.SUCCESS) {
                        speaking.set(false)
                        refreshStatus(
                            "Mesin PLA TTS gagal dibuka.\n" +
                                "Pasang ulang APK hasil build terbaru."
                        )
                        return@runOnUiThread
                    }

                    val engine = tts ?: run {
                        speaking.set(false)
                        refreshStatus("Objek TTS tidak tersedia.")
                        return@runOnUiThread
                    }

                    engine.setOnUtteranceProgressListener(
                        object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                runOnUiThread {
                                    if (!destroyed) {
                                        status.text = "Sedang berbunyi…"
                                    }
                                }
                            }

                            override fun onDone(utteranceId: String?) {
                                runOnUiThread {
                                    speaking.set(false)
                                    if (!destroyed) {
                                        refreshStatus(
                                            "Tes selesai.\n" +
                                                "Jika terdengar, PLA TTS sudah bekerja."
                                        )
                                    }
                                }
                            }

                            @Deprecated("Required by Android API")
                            override fun onError(utteranceId: String?) {
                                fail("Sintesis gagal.")
                            }

                            override fun onError(
                                utteranceId: String?,
                                errorCode: Int
                            ) {
                                fail("Sintesis gagal, kode $errorCode.")
                            }

                            private fun fail(message: String) {
                                runOnUiThread {
                                    speaking.set(false)
                                    if (!destroyed) refreshStatus(message)
                                }
                            }
                        }
                    )

                    val languageResult = engine.setLanguage(
                        Locale("id", "ID")
                    )

                    if (languageResult < TextToSpeech.LANG_AVAILABLE) {
                        speaking.set(false)
                        refreshStatus(
                            "Bahasa Indonesia belum dapat dipilih, " +
                                "kode $languageResult."
                        )
                        return@runOnUiThread
                    }

                    val selectedVoice = engine.voices?.firstOrNull {
                        it.name == VoiceCatalog.INDONESIA_ID
                    }

                    if (selectedVoice != null) {
                        engine.voice = selectedVoice
                    }

                    engine.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(
                                AudioAttributes.CONTENT_TYPE_SPEECH
                            )
                            .build()
                    )

                    engine.setSpeechRate(1.0f)
                    engine.setPitch(1.0f)

                    val text = input.text.toString().trim().ifBlank {
                        "Halo, ini tes suara PLA TTS."
                    }

                    val params = Bundle().apply {
                        putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
                        putInt(
                            TextToSpeech.Engine.KEY_PARAM_STREAM,
                            AudioManager.STREAM_MUSIC
                        )
                    }

                    val queued = engine.speak(
                        text,
                        TextToSpeech.QUEUE_FLUSH,
                        params,
                        "pla-test-${System.currentTimeMillis()}"
                    )

                    if (queued != TextToSpeech.SUCCESS) {
                        speaking.set(false)
                        refreshStatus("Perintah bicara ditolak Android.")
                    } else {
                        status.text =
                            "Memproses suara. Naikkan volume media bila perlu."
                    }
                }
            },
            packageName
        )

        tts = created
    }

    private fun releaseTts() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    override fun onDestroy() {
        destroyed = true
        speaking.set(false)
        releaseTts()
        super.onDestroy()
    }
}