package com.pla.tts

import android.content.Context
import android.content.SharedPreferences

class PlaSettings(ctx: Context) {
    private val prefs: SharedPreferences = ctx.getSharedPreferences("pla_tts", Context.MODE_PRIVATE)

    var speed: Float
        get() = prefs.getFloat("speed", 1.0f)
        set(v) = prefs.edit().putFloat("speed", v).apply()

    var pitch: Float
        get() = prefs.getFloat("pitch", 1.0f)
        set(v) = prefs.edit().putFloat("pitch", v).apply()

    var volume: Float
        get() = prefs.getFloat("volume", 1.0f)
        set(v) = prefs.edit().putFloat("volume", v).apply()

    var readEmoji: Boolean
        get() = prefs.getBoolean("read_emoji", true)
        set(v) = prefs.edit().putBoolean("read_emoji", v).apply()

    var readPunctuation: Boolean
        get() = prefs.getBoolean("read_punct", false)
        set(v) = prefs.edit().putBoolean("read_punct", v).apply()

    var activeVoiceId: String
        get() = prefs.getString("active_voice", "") ?: ""
        set(v) = prefs.edit().putString("active_voice", v).apply()
}