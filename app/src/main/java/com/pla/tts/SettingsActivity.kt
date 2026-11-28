package com.pla.tts

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class SettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val padding = (24 * resources.displayMetrics.density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
        }

        root.addView(TextView(this).apply {
            text =
                "Kecepatan dan tinggi nada diatur melalui slider " +
                    "Output text-to-speech Android.\n\n" +
                    "PLA TTS sekarang memakai nilai slider tersebut."
            textSize = 17f
        })

        root.addView(Button(this).apply {
            text = "Kembali ke PLA TTS"
            setOnClickListener {
                startActivity(
                    Intent(this@SettingsActivity, MainActivity::class.java)
                )
                finish()
            }
        })

        setContentView(root)
    }
}