package com.pla.tts

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private lateinit var vm: VoiceManager
    private lateinit var settings: PlaSettings
    private lateinit var statusText: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var progressText: TextView
    private lateinit var catalogContainer: LinearLayout
    private var downloadJob: Job? = null
    private var tts: TextToSpeech? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        vm = VoiceManager(this); settings = PlaSettings(this)
        statusText = findViewById(R.id.statusText)
        progressBar = findViewById(R.id.progressBar)
        progressText = findViewById(R.id.progressText)
        catalogContainer = findViewById(R.id.catalogContainer)
        findViewById<MaterialButton>(R.id.btnOpenSettings).setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
        findViewById<MaterialButton>(R.id.btnTest).setOnClickListener { testSpeak() }
        tts = TextToSpeech(this) { if (it == TextToSpeech.SUCCESS) tts?.language = Locale("id", "ID") }
        buildCatalogUi()
    }

    private fun buildCatalogUi() {
        catalogContainer.removeAllViews()
        val activeId = settings.activeVoiceId
        for (voice in VoiceCatalog.voices) {
            val card = MaterialCardView(this).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 12 }
                radius = 12f; cardElevation = 4f; setContentPadding(24, 20, 24, 20)
            }
            val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT) }
            inner.addView(TextView(this).apply { text = voice.displayName; textSize = 16f; setTextColor(Color.parseColor("#1565C0")); typeface = Typeface.DEFAULT_BOLD })
            inner.addView(TextView(this).apply { text = "${voice.language} • ${voice.quality} • ${voice.gender} • ~${voice.sizeMb} MB"; textSize = 12f; setTextColor(Color.GRAY) })
            inner.addView(TextView(this).apply { text = voice.description; textSize = 13f; setPadding(0, 8, 0, 8) })
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val installed = vm.isVoiceInstalled(voice.id); val isActive = voice.id == activeId && installed
            if (isActive) row.addView(TextView(this).apply { text = "✓ AKTIF"; textSize = 13f; setTextColor(Color.parseColor("#2E7D32")); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 8, 16, 0) })
            if (!installed) {
                row.addView(MaterialButton(this).apply { text = "Unduh"; textSize = 13f; setOnClickListener { startDownload(voice.id) } })
            } else {
                if (!isActive) row.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply { text = "Aktifkan"; textSize = 13f; setOnClickListener { settings.activeVoiceId = voice.id; Toast.makeText(this@MainActivity, "${voice.displayName} aktif!", Toast.LENGTH_SHORT).show(); buildCatalogUi() } })
                row.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply { text = "Hapus"; textSize = 13f; setOnClickListener { AlertDialog.Builder(this@MainActivity).setMessage(R.string.main_delete_confirm).setPositiveButton(android.R.string.ok) { _, _ -> vm.deleteVoice(voice.id); if (settings.activeVoiceId == voice.id) settings.activeVoiceId = ""; buildCatalogUi() }.setNegativeButton(android.R.string.cancel, null).show() } })
            }
            inner.addView(row); card.addView(inner); catalogContainer.addView(card)
        }
        updateStatus()
    }

    private fun updateStatus() {
        val id = settings.activeVoiceId
        statusText.text = if (id.isNotEmpty() && vm.isVoiceInstalled(id)) "Suara aktif: ${VoiceCatalog.findById(id)?.displayName ?: id}"
        else if (vm.installedVoices().isEmpty()) getString(R.string.main_no_voice)
        else "Ada ${vm.installedVoices().size} suara terpasang. Aktifkan salah satu."
    }

    private fun startDownload(id: String) {
        progressBar.visibility = View.VISIBLE; progressText.visibility = View.VISIBLE; progressBar.progress = 0
        downloadJob = lifecycleScope.launch {
            val ok = vm.downloadVoice(id) { p -> runOnUiThread { progressBar.progress = p; progressText.text = getString(R.string.main_downloading, p) } }
            runOnUiThread {
                progressBar.visibility = View.GONE; progressText.visibility = View.GONE
                if (ok) { if (settings.activeVoiceId.isEmpty()) settings.activeVoiceId = id; Toast.makeText(this@MainActivity, R.string.main_download_success, Toast.LENGTH_LONG).show() }
                else Toast.makeText(this@MainActivity, getString(R.string.main_download_error, "Periksa koneksi"), Toast.LENGTH_LONG).show()
                buildCatalogUi()
            }
        }
    }

    private fun testSpeak() {
        val id = settings.activeVoiceId
        if (id.isEmpty() || !vm.isVoiceInstalled(id)) { Toast.makeText(this, "Unduh & aktifkan suara dulu!", Toast.LENGTH_SHORT).show(); return }
        tts?.speak(getString(R.string.main_test_text), TextToSpeech.QUEUE_FLUSH, null, "test")
    }

    override fun onResume() { super.onResume(); buildCatalogUi() }
    override fun onDestroy() { downloadJob?.cancel(); tts?.shutdown(); super.onDestroy() }
}