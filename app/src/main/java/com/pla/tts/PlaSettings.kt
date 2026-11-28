package com.pla.tts

import android.content.Context

class PlaSettings(ctx: Context) {
    private val p = ctx.getSharedPreferences("pla_tts", Context.MODE_PRIVATE)
    var speed: Float get()=p.getFloat("speed",1f);set(v)=p.edit().putFloat("speed",v).apply()
    var pitch: Float get()=p.getFloat("pitch",1f);set(v)=p.edit().putFloat("pitch",v).apply()
    var volume: Float get()=p.getFloat("volume",1f);set(v)=p.edit().putFloat("volume",v).apply()
    var readEmoji: Boolean get()=p.getBoolean("read_emoji",true);set(v)=p.edit().putBoolean("read_emoji",v).apply()
    var readPunctuation: Boolean get()=p.getBoolean("read_punct",false);set(v)=p.edit().putBoolean("read_punct",v).apply()
    var activeVoiceId: String get()=p.getString("active_voice","")?:"";set(v)=p.edit().putString("active_voice",v).apply()
}