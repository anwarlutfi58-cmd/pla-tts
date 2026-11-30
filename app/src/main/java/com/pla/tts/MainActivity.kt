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
    private lateinit var status: TextView; private lateinit var input: EditText; private lateinit var progress: ProgressBar
    private lateinit var voiceButton: Button; private lateinit var testButton: Button; private lateinit var settingsButton: Button
    private lateinit var cacheButton: Button; private lateinit var cacheInfo: TextView
    private lateinit var speedLabel: TextView; private lateinit var speedSeek: SeekBar
    private lateinit var volumeLabel: TextView; private lateinit var volumeSeek: SeekBar
    private lateinit var pitchLabel: TextView; private lateinit var pitchSeek: SeekBar
    private val speaking = AtomicBoolean(false); private val caching = AtomicBoolean(false)
    private var destroyed = false; private var engine: TtsEngine? = null; private var audioTrack: AudioTrack? = null
    private lateinit var settings: PlaSettings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); settings = PlaSettings(this)
        val d = resources.displayMetrics.density; fun dp(v: Int) = (v * d).toInt()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(20), dp(20), dp(20)) }
        root.addView(TextView(this).apply { text = "PLA TTS — Bahasa Indonesia"; textSize = 24f })
        status = TextView(this).apply { textSize = 16f; setPadding(0, dp(16), 0, dp(12)) }; root.addView(status)
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; isIndeterminate = false }; root.addView(progress)
        voiceButton = Button(this).apply { setOnClickListener { onVoiceButtonClick() } }; root.addView(voiceButton)
        input = EditText(this).apply { hint = "Teks untuk dicoba"; setText(VoiceCatalog.SAMPLE_TEXT); minLines = 3 }; root.addView(input)
        testButton = Button(this).apply { text = "Tes Suara PLA TTS"; setOnClickListener { speakTest() } }; root.addView(testButton)

        // === CACHE BUTTON & INFO ===
        cacheInfo = TextView(this).apply { textSize = 14f; setPadding(0, dp(8), 0, dp(4)) }; root.addView(cacheInfo)
        cacheButton = Button(this).apply { text = "🧠 Bangun Cache Frasa Umum"; setOnClickListener { buildCache() } }; root.addView(cacheButton)

        settingsButton = Button(this).apply { text = "Buka Pengaturan TTS Android"; setOnClickListener { try { startActivity(Intent("com.android.settings.TTS_SETTINGS")) } catch (_: Exception) { startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) } } }; root.addView(settingsButton)

        // KECEPATAN
        root.addView(TextView(this).apply { text = "⚡ Kecepatan (0.5–3.0x)"; textSize = 16f; setPadding(0, dp(24), 0, dp(4)) })
        speedLabel = TextView(this).apply { textSize = 14f }; root.addView(speedLabel)
        speedSeek = SeekBar(this).apply { max = 250; progress = ((settings.speed - 0.5f) * 100).toInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(sb: SeekBar?, p: Int, fu: Boolean) { val s = 0.5f + p / 100f; speedLabel.text = String.format("%.1fx", s); if (fu) settings.speed = s }; override fun onStartTrackingTouch(sb: SeekBar?) {}; override fun onStopTrackingTouch(sb: SeekBar?) {} })
        }; speedLabel.text = String.format("%.1fx", settings.speed); root.addView(speedSeek)

        // NADA
        root.addView(TextView(this).apply { text = "🎵 Nada (0.5–2.0x)"; textSize = 16f; setPadding(0, dp(16), 0, dp(4)) })
        pitchLabel = TextView(this).apply { textSize = 14f }; root.addView(pitchLabel)
        pitchSeek = SeekBar(this).apply { max = 150; progress = ((settings.pitch - 0.5f) * 100).toInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(sb: SeekBar?, p: Int, fu: Boolean) { val s = 0.5f + p / 100f; pitchLabel.text = String.format("%.1fx", s); if (fu) settings.pitch = s }; override fun onStartTrackingTouch(sb: SeekBar?) {}; override fun onStopTrackingTouch(sb: SeekBar?) {} })
        }; pitchLabel.text = String.format("%.1fx", settings.pitch); root.addView(pitchSeek)

        // VOLUME
        root.addView(TextView(this).apply { text = "🔊 Volume (0–400%, 100%=normal)"; textSize = 16f; setPadding(0, dp(16), 0, dp(4)) })
        volumeLabel = TextView(this).apply { textSize = 14f }; root.addView(volumeLabel)
        volumeSeek = SeekBar(this).apply { max = 400; progress = settings.volume
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(sb: SeekBar?, p: Int, fu: Boolean) { volumeLabel.text = "$p%"; if (fu) settings.volume = p }; override fun onStartTrackingTouch(sb: SeekBar?) {}; override fun onStopTrackingTouch(sb: SeekBar?) {} })
        }; volumeLabel.text = "${settings.volume}%"; root.addView(volumeSeek)

        setContentView(ScrollView(this).apply { addView(root) }); refreshStatus()
    }

    private fun refreshStatus(msg: String? = null) {
        val vm = VoiceManager(this); val inst = vm.isInstalled(VoiceCatalog.INDONESIA_ID)
        status.text = msg ?: when { vm.isTested(VoiceCatalog.INDONESIA_ID) -> "✅ Suara terpasang & berhasil."; inst -> "Paket terpasang. Tekan Tes."; else -> "Belum terpasang. Tekan Unduh." }
        voiceButton.text = if (inst) "🗑 Hapus Data Suara" else "⬇ Unduh Suara Indonesia"
        voiceButton.isEnabled = !VoiceInstaller.running.get() && !speaking.get() && !caching.get()
        testButton.isEnabled = inst && !VoiceInstaller.running.get() && !speaking.get() && !caching.get()
        cacheButton.isEnabled = inst && !VoiceInstaller.running.get() && !speaking.get() && !caching.get()
        cacheInfo.text = "🧠 Cache: ${PhraseCache.count(this)} frasa tersimpan"
    }

    private fun onVoiceButtonClick() {
        if (VoiceManager(this).isInstalled(VoiceCatalog.INDONESIA_ID)) AlertDialog.Builder(this).setTitle("Hapus Data Suara").setMessage("Data suara DAN cache akan dihapus. Lanjutkan?").setPositiveButton("Hapus") { _, _ -> VoiceManager(this).deleteVoice(); PhraseCache.clear(this); releaseEngine(); refreshStatus("Dihapus."); toast("Dihapus") }.setNegativeButton("Batal", null).show()
        else startDownload()
    }

    private fun startDownload() {
        if (!VoiceInstaller.running.compareAndSet(false, true)) { toast("Sedang mengunduh."); return }
        releaseEngine(); progress.progress = 0; refreshStatus("Mengunduh…")
        Thread { val r = runCatching { VoiceInstaller.install(this) { p, l -> runOnUiThread { if (!destroyed) { progress.isIndeterminate = p < 0; if (p >= 0) progress.progress = p; status.text = l } } } }
            runOnUiThread { VoiceInstaller.running.set(false); r.onSuccess { settings.activeVoice = VoiceCatalog.INDONESIA_ID; refreshStatus("Terpasang! Membangun cache…"); buildCache() }.onFailure { refreshStatus("Gagal: ${it.message}") } } }.start()
    }

    private fun buildCache() {
        if (!caching.compareAndSet(false, true)) { toast("Cache sedang dibangun."); return }
        refreshStatus("Membangun cache frasa umum…")
        Thread {
            try {
                val eng = TtsEngine(applicationContext)
                if (!eng.load(VoiceCatalog.INDONESIA_ID)) { runOnUiThread { caching.set(false); refreshStatus("Gagal muat model untuk cache.") }; return@Thread }
                val built = PhraseCache.buildCache(this, eng, VoiceCatalog.INDONESIA_ID, settings.speed, settings.pitch, settings.volume) { p, l ->
                    runOnUiThread { if (!destroyed) { progress.progress = p; status.text = l } }
                }
                eng.unload()
                runOnUiThread { caching.set(false); refreshStatus("✅ Cache selesai: $built frasa siap instan!") }
            } catch (e: Throwable) { runOnUiThread { caching.set(false); refreshStatus("Cache error: ${e.message}") } }
        }.start()
    }

    private fun speakTest() {
        if (!VoiceManager(this).hasFiles(VoiceCatalog.INDONESIA_ID)) { refreshStatus("Unduh dulu."); return }
        if (!speaking.compareAndSet(false, true)) { toast("Sedang berjalan."); return }
        refreshStatus("Memuat…"); testButton.isEnabled = false
        Thread { try {
            val eng = TtsEngine(applicationContext); engine = eng
            if (!eng.load(VoiceCatalog.INDONESIA_ID)) { runOnUiThread { speaking.set(false); refreshStatus("Gagal muat.") }; return@Thread }
            val sr = eng.sampleRate()
            val bufSz = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(sr * 2)
            val track = AudioTrack(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(), AudioFormat.Builder().setSampleRate(sr).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(), bufSz, AudioTrack.MODE_STREAM, AudioManager.AUDIO_SESSION_ID_GENERATE)
            track.setVolume(1.0f); audioTrack = track; track.play()
            runOnUiThread { if (!destroyed) status.text = "Menghasilkan suara…" }
            val text = input.text.toString().trim().ifBlank { VoiceCatalog.SAMPLE_TEXT }
            val ok = eng.synthesize(VoiceCatalog.INDONESIA_ID, text, settings.speed, settings.pitch, settings.volume) { pcm -> if (destroyed || !speaking.get()) false else track.write(pcm, 0, pcm.size) > 0 }
            track.stop(); track.release(); audioTrack = null; eng.unload(); engine = null
            runOnUiThread { speaking.set(false); if (!destroyed) refreshStatus(if (ok) "✅ Berhasil!" else "❌ Gagal.") }
        } catch (e: Throwable) { runCatching { audioTrack?.stop() }; runCatching { audioTrack?.release() }; audioTrack = null; runCatching { engine?.unload() }; engine = null; runOnUiThread { speaking.set(false); if (!destroyed) refreshStatus("Error: ${e.message}") } } }.start()
    }

    private fun releaseEngine() { runCatching { audioTrack?.stop() }; runCatching { audioTrack?.release() }; audioTrack = null; runCatching { engine?.unload() }; engine = null }
    private fun toast(m: String) { Toast.makeText(this, m, Toast.LENGTH_LONG).show() }
    override fun onDestroy() { destroyed = true; speaking.set(false); caching.set(false); releaseEngine(); super.onDestroy() }
}