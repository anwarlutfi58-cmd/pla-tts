package com.pla.tts

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.text.DecimalFormat

class MainActivity : AppCompatActivity() {

    private lateinit var mm: ModelManager
    private lateinit var downloader: ModelDownloader
    private var job: Job? = null

    private lateinit var statusText: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var progressText: TextView
    private lateinit var speedText: TextView
    private lateinit var btnDownload: MaterialButton
    private lateinit var btnCancel: MaterialButton
    private lateinit var btnRedownload: MaterialButton
    private lateinit var btnOpenSettings: MaterialButton
    private lateinit var btnDelete: MaterialButton
    private lateinit var btnDownloadCustom: MaterialButton
    private lateinit var customUrl: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        mm = ModelManager(this)
        downloader = ModelDownloader(this)

        statusText = findViewById(R.id.statusText)
        progressBar = findViewById(R.id.progressBar)
        progressText = findViewById(R.id.progressText)
        speedText = findViewById(R.id.speedText)
        btnDownload = findViewById(R.id.btnDownload)
        btnCancel = findViewById(R.id.btnCancel)
        btnRedownload = findViewById(R.id.btnRedownload)
        btnOpenSettings = findViewById(R.id.btnOpenSettings)
        btnDelete = findViewById(R.id.btnDelete)
        btnDownloadCustom = findViewById(R.id.btnDownloadCustom)
        customUrl = findViewById(R.id.customUrl)

        btnDownload.setOnClickListener { startDownload(candidates = VoiceConfig.MODEL_URL_CANDIDATES) }
        btnRedownload.setOnClickListener {
            AlertDialog.Builder(this)
                .setMessage(R.string.main_delete_confirm)
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    mm.deleteModel()
                    refreshUi()
                    startDownload(candidates = VoiceConfig.MODEL_URL_CANDIDATES)
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
        btnCancel.setOnClickListener { downloader.cancel() }
        btnOpenSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        btnDelete.setOnClickListener {
            AlertDialog.Builder(this)
                .setMessage(R.string.main_delete_confirm)
                .setPositiveButton(android.R.string.ok) { _, _ -> mm.deleteModel(); refreshUi() }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
        btnDownloadCustom.setOnClickListener {
            val url = customUrl.text.toString().trim()
            if (!url.startsWith("http") || !url.endsWith(".onnx")) {
                Toast.makeText(this, "URL harus .onnx", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            startDownload(custom = url)
        }

        refreshUi()
    }

    private fun refreshUi() {
        val ready = mm.isModelReady()
        if (ready) {
            statusText.text = getString(R.string.main_status_ready)
            btnDownload.visibility = View.GONE
            btnRedownload.visibility = View.VISIBLE
            btnOpenSettings.visibility = View.VISIBLE
            btnDelete.visibility = View.VISIBLE
            val sizeMb = mm.totalModelSizeBytes() / (1024.0 * 1024.0)
            statusText.append("\n" + getString(R.string.main_model_size, "%.1f MB".format(sizeMb)))
        } else {
            statusText.text = getString(R.string.main_status_missing)
            btnDownload.visibility = View.VISIBLE
            btnRedownload.visibility = View.GONE
            btnOpenSettings.visibility = View.GONE
            btnDelete.visibility = View.GONE
        }
    }

    private fun startDownload(candidates: List<String>? = null, custom: String? = null) {
        setDownloadingUi(true)
        job = lifecycleScope.launch {
            val progressCb: (ModelDownloader.Progress) -> Unit = { p ->
                runOnUiThread {
                    progressBar.progress = p.percent
                    progressText.visibility = View.VISIBLE
                    speedText.visibility = View.VISIBLE
                    val total = if (p.totalBytes > 0) fmtBytes(p.totalBytes) else "?"
                    progressText.text = getString(
                        R.string.main_downloading,
                        p.percent, fmtBytes(p.bytesDownloaded), total
                    )
                    speedText.text = getString(R.string.main_download_speed, fmtBytes(p.speedBps))
                }
            }

            val result = if (custom != null) {
                downloader.downloadFromCustomUrl(custom, mm.modelFile, mm.configFile, progressCb)
            } else {
                downloader.downloadFromCandidates(
                    candidates ?: VoiceConfig.MODEL_URL_CANDIDATES,
                    mm.modelFile, mm.configFile, progressCb
                )
            }

            runOnUiThread {
                setDownloadingUi(false)
                when (result) {
                    is ModelDownloader.Result.Success -> {
                        Toast.makeText(this@MainActivity, R.string.main_download_success, Toast.LENGTH_LONG).show()
                        refreshUi()
                    }
                    is ModelDownloader.Result.Failure -> {
                        val msg = getString(R.string.main_download_error, result.message)
                        statusText.text = msg
                        Toast.makeText(this@MainActivity, "Gagal unduh", Toast.LENGTH_LONG).show()
                    }
                    ModelDownloader.Result.Cancelled -> {
                        Toast.makeText(this@MainActivity, R.string.main_download_cancelled, Toast.LENGTH_SHORT).show()
                        refreshUi()
                    }
                }
            }
        }
    }

    private fun setDownloadingUi(downloading: Boolean) {
        progressBar.visibility = if (downloading) View.VISIBLE else View.GONE
        progressText.visibility = if (downloading) View.VISIBLE else View.GONE
        speedText.visibility = if (downloading) View.VISIBLE else View.GONE
        btnDownload.visibility = if (downloading) View.GONE else btnDownload.visibility
        btnCancel.visibility = if (downloading) View.VISIBLE else View.GONE
        btnDownloadCustom.isEnabled = !downloading
        btnRedownload.isEnabled = !downloading
        btnDelete.isEnabled = !downloading
        if (downloading) {
            progressBar.progress = 0
            statusText.text = getString(R.string.main_downloading, 0, "0 B", "?")
        }
    }

    private fun fmtBytes(b: Long): String {
        if (b <= 0) return "0 B"
        val kb = b / 1024.0
        if (kb < 1024) return "%.0f KB".format(kb)
        val mb = kb / 1024.0
        return "%.1f MB".format(mb)
    }

    override fun onDestroy() {
        job?.cancel()
        super.onDestroy()
    }
}