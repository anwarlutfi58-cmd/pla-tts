package com.pla.tts

import android.os.Bundle
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton

class SettingsActivity : AppCompatActivity() {

    private lateinit var s: PlaSettings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        s = PlaSettings(this)

        val speedBar = findViewById<SeekBar>(R.id.seekSpeed)
        val pitchBar = findViewById<SeekBar>(R.id.seekPitch)
        val volumeBar = findViewById<SeekBar>(R.id.seekVolume)
        val speedLabel = findViewById<TextView>(R.id.labelSpeed)
        val pitchLabel = findViewById<TextView>(R.id.labelPitch)
        val volumeLabel = findViewById<TextView>(R.id.labelVolume)
        val emojiSwitch = findViewById<Switch>(R.id.switchEmoji)
        val punctSwitch = findViewById<Switch>(R.id.switchPunct)
        val cacheSwitch = findViewById<Switch>(R.id.switchCache)
        val btnSave = findViewById<MaterialButton>(R.id.btnSave)
        val btnReset = findViewById<MaterialButton>(R.id.btnReset)

        speedBar.progress = ((s.speed - 0.5f) * 100).toInt().coerceIn(0, 150)
        pitchBar.progress = ((s.pitch - 0.5f) * 100).toInt().coerceIn(0, 150)
        volumeBar.progress = (s.volume * 100).toInt().coerceIn(0, 100)

        fun updateSpeed() {
            val v = 0.5f + speedBar.progress / 100f
            speedLabel.text = "Kecepatan: %.2fx".format(v)
        }
        fun updatePitch() {
            val v = 0.5f + pitchBar.progress / 100f
            pitchLabel.text = "Nada: %.2fx".format(v)
        }
        fun updateVolume() {
            val v = volumeBar.progress / 100f
            volumeLabel.text = "Volume: %.0f%%".format(v * 100)
        }
        updateSpeed(); updatePitch(); updateVolume()

        speedBar.setOnSeekBarChangeListener(simpleListener { updateSpeed() })
        pitchBar.setOnSeekBarChangeListener(simpleListener { updatePitch() })
        volumeBar.setOnSeekBarChangeListener(simpleListener { updateVolume() })

        emojiSwitch.isChecked = s.readEmoji
        punctSwitch.isChecked = s.readPunctuation
        cacheSwitch.isChecked = s.useCache

        btnSave.setOnClickListener {
            s.speed = 0.5f + speedBar.progress / 100f
            s.pitch = 0.5f + pitchBar.progress / 100f
            s.volume = volumeBar.progress / 100f
            s.readEmoji = emojiSwitch.isChecked
            s.readPunctuation = punctSwitch.isChecked
            s.useCache = cacheSwitch.isChecked
            finish()
        }

        btnReset.setOnClickListener {
            speedBar.progress = 50
            pitchBar.progress = 50
            volumeBar.progress = 100
            emojiSwitch.isChecked = true
            punctSwitch.isChecked = false
            cacheSwitch.isChecked = true
            updateSpeed(); updatePitch(); updateVolume()
        }
    }

    private fun simpleListener(onChange: () -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) = onChange()
        override fun onStartTrackingTouch(sb: SeekBar?) {}
        override fun onStopTrackingTouch(sb: SeekBar?) {}
    }
}