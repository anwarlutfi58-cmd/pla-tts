package com.pla.tts

import android.content.Context

class EmojiReader(ctx: Context) {
    private val map: Map<String, String> = runCatching {
        ctx.assets.open("emoji_map.txt").bufferedReader().useLines { lines ->
            lines.mapNotNull { line ->
                val i = line.indexOf('\t').let { if (it >= 0) it else line.indexOf('|') }
                if (i > 0 && i < line.length - 1) { val e = line.substring(0, i).trim(); val d = line.substring(i + 1).trim(); if (e.isNotEmpty() && d.isNotEmpty()) e to d else null } else null
            }.toMap()
        }
    }.getOrDefault(emptyMap())

    fun replace(text: String): String {
        if (map.isEmpty()) return text
        val sb = StringBuilder(); var i = 0
        while (i < text.length) {
            var matched = false
            for ((e, d) in map) { if (text.startsWith(e, i)) { sb.append(" ").append(d).append(" "); i += e.length; matched = true; break } }
            if (!matched) { sb.append(text[i]); i++ }
        }
        return sb.toString()
    }
}