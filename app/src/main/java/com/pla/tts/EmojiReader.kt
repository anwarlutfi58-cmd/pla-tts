package com.pla.tts

import android.content.Context

class EmojiReader(ctx: Context) {

    private val map: Map<String, String> = runCatching {
        ctx.assets.open("emoji_map.txt").bufferedReader().useLines { lines ->
            lines.mapNotNull { line ->
                val idx = line.indexOf('|')
                if (idx > 0 && idx < line.length - 1) {
                    val emoji = line.substring(0, idx).trim()
                    val desc = line.substring(idx + 1).trim()
                    if (emoji.isNotEmpty() && desc.isNotEmpty()) emoji to desc else null
                } else null
            }.toMap()
        }
    }.getOrDefault(emptyMap())

    fun replace(text: String): String {
        if (map.isEmpty()) return text
        var s = text
        val keys = map.keys.sortedByDescending { it.length }
        for (k in keys) {
            if (s.contains(k)) s = s.replace(k, " ${map[k]} ")
        }
        return s
    }
}