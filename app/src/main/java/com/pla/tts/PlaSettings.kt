package com.pla.tts

import android.content.Context

class PlaSettings(context: Context) {
    private val prefs = context.getSharedPreferences("pla_tts", Context.MODE_PRIVATE)

    var activeVoice: String
        get() = prefs.getString("active_voice", VoiceCatalog.INDONESIA_ID) ?: VoiceCatalog.INDONESIA_ID
        set(value) { prefs.edit().putString("active_voice", value).apply() }

    var speed: Float
        get() = prefs.getFloat("speed", 1.0f).coerceIn(0.5f, 3.0f)
        set(value) { prefs.edit().putFloat("speed", value.coerceIn(0.5f, 3.0f)).apply() }

    // Volume 0-400% (100%=normal, 400%=4x lipat dengan soft clip)
    var volume: Int
        get() = prefs.getInt("volume", 150).coerceIn(0, 400)
        set(value) { prefs.edit().putInt("volume", value.coerceIn(0, 400)).apply() }

    var pitch: Float
        get() = prefs.getFloat("pitch", 1.0f).coerceIn(0.5f, 2.0f)
        set(value) { prefs.edit().putFloat("pitch", value.coerceIn(0.5f, 2.0f)).apply() }
}