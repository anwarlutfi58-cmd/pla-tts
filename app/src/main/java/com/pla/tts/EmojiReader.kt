package com.pla.tts

import android.content.Context

class EmojiReader(ctx: Context) {
    private val map: Map<String, String> = runCatching {
        ctx.assets.open("emoji_map.txt").bufferedReader().useLines { lines ->
            lines.mapNotNull { line ->
                val sepIdx = line.indexOf('\t').let { if (it >= 0) it else line.indexOf('|') }
                if (sepIdx > 0 && sepIdx < line.length - 1) {
                    val emoji = line.substring(0, sepIdx).trim()
                    val desc = line.substring(sepIdx + 1).trim()
                    if (emoji.isNotEmpty() && desc.isNotEmpty()) emoji to desc else null
                } else null
            }.toMap()
        }
    }.getOrDefault(emptyMap())

    fun replace(text: String): String {
        if (map.isEmpty()) return text
        val sb = StringBuilder()
        var i = 0
        while (i < text.length) {
            var matched = false
            for ((emoji, desc) in map) {
                if (text.startsWith(emoji, i)) {
                    sb.append(" ").append(desc).append(" ")
                    i += emoji.length
                    matched = true
                    break
                }
            }
            if (!matched) { sb.append(text[i]); i++ }
        }
        return sb.toString()
    }
}