package com.pla.tts

import android.content.Context
import java.io.File

/**
 * Cek keberadaan model, path penyimpanan, dan operasi hapus.
 * Model disimpan di filesDir/voices/.
 */
class ModelManager(private val ctx: Context) {

    val voicesDir: File get() = File(ctx.filesDir, "voices").apply { mkdirs() }

    val modelFile: File get() = File(voicesDir, VoiceConfig.DEFAULT.modelFileName)
    val configFile: File get() = File(voicesDir, VoiceConfig.DEFAULT.configFileName)

    fun isModelReady(): Boolean =
        modelFile.exists() && modelFile.length() > 1024 &&
        configFile.exists() && configFile.length() > 16

    fun deleteModel() {
        modelFile.delete()
        configFile.delete()
    }

    fun totalModelSizeBytes(): Long =
        (if (modelFile.exists()) modelFile.length() else 0) +
        (if (configFile.exists()) configFile.length() else 0)
}