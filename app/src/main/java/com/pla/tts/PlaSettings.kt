package com.platts

import android.content.Context
import android.content.SharedPreferences

class PlaSettings(ctx: Context) {
    private val prefs: SharedPreferences =
        ctx.getSharedPreferences("pla_tts", Context.MODE_PRIVATE)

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
        get() = prefs.getBoolean("read_punct", false)  // default: jeda saja
        set(v) = prefs.edit().putBoolean("read_punct", v).apply()

    var style: String
        get() = prefs.getString("style", "netral") ?: "netral"
        set(v) = prefs.edit().putString("style", v).apply()

    var useCache: Boolean
        get() = prefs.getBoolean("use_cache", true)
        set(v) = prefs.edit().putBoolean("use_cache", v).apply()
}