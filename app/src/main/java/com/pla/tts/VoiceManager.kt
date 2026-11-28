package com.pla.tts

import android.content.Context
import org.json.JSONObject
import java.io.File

class VoiceManager(private val context: Context) {
    val root: File
        get() = File(context.filesDir, "voices").apply { mkdirs() }

    val voiceDirectory: File
        get() = File(root, VoiceCatalog.PACKAGE_DIRECTORY)

    val modelFile: File
        get() = File(voiceDirectory, VoiceCatalog.MODEL_FILE)

    val tokensFile: File
        get() = File(voiceDirectory, "tokens.txt")

    val espeakDirectory: File
        get() = File(voiceDirectory, "espeak-ng-data")

    val markerFile: File
        get() = File(voiceDirectory, "pla-ready.json")

    fun isInstalled(id: String): Boolean {
        if (id != VoiceCatalog.INDONESIA_ID) return false

        val requiredData = listOf(
            "phontab",
            "phonindex",
            "phondata",
            "intonations"
        )

        if (!modelFile.isFile || modelFile.length() < 1_000_000L) {
            return false
        }

        if (!tokensFile.isFile || tokensFile.length() < 100L) {
            return false
        }

        if (!requiredData.all {
                File(espeakDirectory, it).isFile
            }
        ) {
            return false
        }

        return runCatching {
            val marker = JSONObject(markerFile.readText())
            marker.optString("voice") == VoiceCatalog.INDONESIA_ID &&
                marker.optBoolean("tested")
        }.getOrDefault(false)
    }

    fun markTested(sampleRate: Int, sampleCount: Int) {
        markerFile.writeText(
            JSONObject()
                .put("voice", VoiceCatalog.INDONESIA_ID)
                .put("tested", true)
                .put("sampleRate", sampleRate)
                .put("sampleCount", sampleCount)
                .toString()
        )
    }

    fun deleteVoice() {
        root.deleteRecursively()
        root.mkdirs()
    }
}