package com.pla.tts

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var input: EditText
    private lateinit var progress: ProgressBar
    private lateinit var voiceButton: Button
    private lateinit var testButton: Button
    private lateinit var settingsButton: Button
    private lateinit var speedLabel: TextView
    private lateinit var speedSeek: SeekBar
    private lateinit var volumeLabel: TextView
    private lateinit var volumeSeek: SeekBar

    private val speaking = AtomicBoolean(false)
    private var destroyed = false
    private var engine: TtsEngine? = null
    private var audioTrack: AudioTrack? = null
    private lateinit var settings: PlaSettings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = PlaSettings(this)

        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(20), dp(20), dp(20))
        }

        root.addView(TextView(this).apply { text = "PLA TTS — Bahasa Indonesia"; textSize = 24f })

        status = TextView(this).apply { textSize = 16f; setPadding(0, dp(16), 0, dp(12)) }
        root.addView(status)

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; isIndeterminate = false }
        root.addView(progress)

        voiceButton = Button(this).apply { setOnClickListener { onVoiceButtonClick() } }
        root.addView(voiceButton)

        input = EditText(this).apply { hint = "Teks untuk dicoba"; setText(VoiceCatalog.SAMPLE_TEXT); minLines = 3 }
        root.addView(input)

        testButton = Button(this).apply { text = "Tes Suara PLA TTS"; setOnClickListener { speakTest() } }
        root.addView(testButton)

        settingsButton = Button(this).apply {
            text = "Buka Pengaturan TTS Android"
            setOnClickListener { try { startActivity(Intent("com.android.settings.TTS_SETTINGS")) } catch (_: Exception) { startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) } }
        }
        root.addView(settingsButton)

        // === KONTROL KECEPATAN ===
        root.addView(TextView(this).apply { text = "Kecepatan Bicara"; textSize = 16f; setPadding(0, dp(24), 0, dp(4)) })
        speedLabel = TextView(this).apply { textSize = 14f }
        root.addView(speedLabel)
        speedSeek = SeekBar(this).apply {
            max = 150 // 0=0.5x, 75=1.0x, 150=2.0x
            progress = ((settings.speed - 0.5f) * 100).toInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val speed = 0.5f + p / 100f
                    speedLabel.text = String.format("%.1fx", speed)
                    if (fromUser) settings.speed = speed
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        speedLabel.text = String.format("%.1fx", settings.speed)
        root.addView(speedSeek)

        // === KONTROL VOLUME ===
        root.addView(TextView(this).apply { text = "Volume Suara (0–200%)"; textSize = 16f; setPadding(0, dp(16), 0, dp(4)) })
        volumeLabel = TextView(this).apply { textSize = 14f }
        root.addView(volumeLabel)
        volumeSeek = SeekBar(this).apply {
            max = 200
            progress = settings.volume
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    volumeLabel.text = "$p%"
                    if (fromUser) settings.volume = p
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        volumeLabel.text = "${settings.volume}%"
        root.addView(volumeSeek)

        setContentView(ScrollView(this).apply { addView(root) })
        refreshStatus()
    }

    private fun refreshStatus(message: String? = null) {
        val installed = VoiceManager(this).isInstalled(VoiceCatalog.INDONESIA_ID)
        val tested = VoiceManager(this).isTested(VoiceCatalog.INDONESIA_ID)

        status.text = message ?: when {
            tested -> "Suara Indonesia terpasang dan pernah berhasil."
            installed -> "Paket suara sudah terpasang. Tekan Tes Suara."
            else -> "Paket suara belum terpasang. Tekan Unduh."
        }

        voiceButton.text = if (installed) "🗑 Hapus Data Suara" else "⬇ Unduh Suara Indonesia"
        voiceButton.isEnabled = !VoiceInstaller.running.get() && !speaking.get()
        testButton.isEnabled = installed && !VoiceInstaller.running.get() && !speaking.get()
    }

    private fun onVoiceButtonClick() {
        val installed = VoiceManager(this).isInstalled(VoiceCatalog.INDONESIA_ID)
        if (installed) {
            AlertDialog.Builder(this)
                .setTitle("Hapus Data Suara")
                .setMessage("Data suara akan dihapus. Anda perlu mengunduh ulang untuk menggunakan TTS. Lanjutkan?")
                .setPositiveButton("Hapus") { _, _ -> deleteVoiceData() }
                .setNegativeButton("Batal", null)
                .show()
        } else {
            startDownload()
        }
    }

    private fun deleteVoiceData() {
        releaseEngine()
        VoiceManager(this).deleteVoice()
        refreshStatus("Data suara telah dihapus.")
        toast("Data suara dihapus")
    }

    private fun startDownload() {
        if (!VoiceInstaller.running.compareAndSet(false, true)) { toast("Pengunduhan sedang berjalan."); return }
        releaseEngine(); progress.progress = 0
        refreshStatus("Mengunduh paket suara…")

        Thread {
            val result = runCatching {
                VoiceInstaller.install(this) { pct, label ->
                    runOnUiThread { if (!destroyed) { progress.isIndeterminate = pct < 0; if (pct >= 0) progress.progress = pct; status.text = label } }
                }
            }
            runOnUiThread {
                VoiceInstaller.running.set(false)
                result.onSuccess { settings.activeVoice = VoiceCatalog.INDONESIA_ID; refreshStatus("Paket suara terpasang. Tekan Tes Suara.") }
                    .onFailure { refreshStatus("Gagal: ${it.message ?: it.javaClass.simpleName}") }
            }
        }.start()
    }

    private fun speakTest() {
        if (!VoiceManager(this).hasFiles(VoiceCatalog.INDONESIA_ID)) { refreshStatus("Unduh suara terlebih dahulu."); return }
        if (!speaking.compareAndSet(false, true)) { toast("Tes sedang berjalan."); return }

        refreshStatus("Memuat mesin suara…"); testButton.isEnabled = false

        Thread {
            try {
                val eng = TtsEngine(applicationContext); engine = eng
                if (!eng.load(VoiceCatalog.INDONESIA_ID)) {
                    runOnUiThread { speaking.set(false); refreshStatus("Gagal memuat model.") }; return@Thread
                }

                val sr = eng.sampleRate()
                val bufSz = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(4096)
                val track = AudioTrack(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
                    AudioFormat.Builder().setSampleRate(sr).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
                    bufSz, AudioTrack.MODE_STREAM, AudioManager.AUDIO_SESSION_ID_GENERATE
                )
                audioTrack = track; track.play()
                runOnUiThread { if (!destroyed) status.text = "Sedang menghasilkan suara…" }

                val text = input.text.toString().trim().ifBlank { VoiceCatalog.SAMPLE_TEXT }
                val success = eng.synthesize(VoiceCatalog.INDONESIA_ID, text, settings.speed, 1.0f, settings.volume) { pcm ->
                    if (destroyed || !speaking.get()) false else track.write(pcm, 0, pcm.size) > 0
                }

                track.stop(); track.release(); audioTrack = null; eng.unload(); engine = null
                runOnUiThread { speaking.set(false); if (!destroyed) refreshStatus(if (success) "Tes selesai! Suara berhasil." else "Gagal menghasilkan suara.") }
            } catch (e: Throwable) {
                runCatching { audioTrack?.stop() }; runCatching { audioTrack?.release() }; audioTrack = null
                runCatching { engine?.unload() }; engine = null
                runOnUiThread { speaking.set(false); if (!destroyed) refreshStatus("Error: ${e.message}") }
            }
        }.start()
    }

    private fun releaseEngine() {
        runCatching { audioTrack?.stop() }; runCatching { audioTrack?.release() }; audioTrack = null
        runCatching { engine?.unload() }; engine = null
    }

    private fun toast(msg: String) { Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }

    override fun onDestroy() { destroyed = true; speaking.set(false); releaseEngine(); super.onDestroy() }
}