package com.pla.tts

import android.os.Bundle
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton

class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); setContentView(R.layout.activity_settings)
        val s = PlaSettings(this)
        val sp = findViewById<SeekBar>(R.id.seekSpeed); val pi = findViewById<SeekBar>(R.id.seekPitch); val vo = findViewById<SeekBar>(R.id.seekVolume)
        val sl = findViewById<TextView>(R.id.labelSpeed); val pl = findViewById<TextView>(R.id.labelPitch); val vl = findViewById<TextView>(R.id.labelVolume)
        val em = findViewById<Switch>(R.id.switchEmoji); val pu = findViewById<Switch>(R.id.switchPunct)
        sp.progress = ((s.speed - 0.5f) * 100).toInt().coerceIn(0, 150); pi.progress = ((s.pitch - 0.5f) * 100).toInt().coerceIn(0, 150); vo.progress = (s.volume * 100).toInt().coerceIn(0, 100)
        fun us() { sl.text = "Kecepatan: %.2fx".format(0.5f + sp.progress / 100f) }; fun up() { pl.text = "Nada: %.2fx".format(0.5f + pi.progress / 100f) }; fun uv() { vl.text = "Volume: %.0f%%".format(vo.progress.toFloat()) }
        us(); up(); uv()
        sp.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(sb: SeekBar?, p: Int, f: Boolean) = us(); override fun onStartTrackingTouch(sb: SeekBar?) {}; override fun onStopTrackingTouch(sb: SeekBar?) {} })
        pi.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(sb: SeekBar?, p: Int, f: Boolean) = up(); override fun onStartTrackingTouch(sb: SeekBar?) {}; override fun onStopTrackingTouch(sb: SeekBar?) {} })
        vo.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(sb: SeekBar?, p: Int, f: Boolean) = uv(); override fun onStartTrackingTouch(sb: SeekBar?) {}; override fun onStopTrackingTouch(sb: SeekBar?) {} })
        em.isChecked = s.readEmoji; pu.isChecked = s.readPunctuation
        findViewById<MaterialButton>(R.id.btnSave).setOnClickListener { s.speed = 0.5f + sp.progress / 100f; s.pitch = 0.5f + pi.progress / 100f; s.volume = vo.progress / 100f; s.readEmoji = em.isChecked; s.readPunctuation = pu.isChecked; finish() }
        findViewById<MaterialButton>(R.id.btnReset).setOnClickListener { sp.progress = 50; pi.progress = 50; vo.progress = 100; em.isChecked = true; pu.isChecked = false; us(); up(); uv() }
    }
}