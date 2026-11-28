package com.pla.tts

import android.content.Context

class PlaSettings(context: Context) {
    private val preferences =
        context.getSharedPreferences("pla_tts", Context.MODE_PRIVATE)

    var activeVoice: String
        get() = preferences.getString(
            "active_voice",
            VoiceCatalog.INDONESIA_ID
        ) ?: VoiceCatalog.INDONESIA_ID
        set(value) {
            preferences.edit()
                .putString("active_voice", value)
                .apply()
        }
}