package com.pla.tts

import android.content.res.AssetManager

data class OfflineTtsVitsModelConfig(
    var model: String = "",
    var lexicon: String = "",
    var tokens: String = "",
    var dataDir: String = "",
    var dictDir: String = "",
    var noiseScale: Float = 0.667f,
    var noiseScaleW: Float = 0.8f,
    var lengthScale: Float = 1.0f
)

data class OfflineTtsModelConfig(
    var vits: OfflineTtsVitsModelConfig = OfflineTtsVitsModelConfig(),
    var numThreads: Int = 2,
    var debug: Boolean = false,
    var provider: String = "cpu"
)

data class OfflineTtsConfig(
    var model: OfflineTtsModelConfig = OfflineTtsModelConfig(),
    var ruleFsts: String = "",
    var ruleFars: String = "",
    var maxNumSentences: Int = 2,
    var silenceScale: Float = 0.2f
)

class GeneratedAudio(
    val samples: FloatArray,
    val sampleRate: Int
) {
    fun save(filename: String): Boolean = saveImpl(filename, samples, sampleRate)
    private external fun saveImpl(filename: String, samples: FloatArray, sampleRate: Int): Boolean
}

class OfflineTts(
    assetManager: AssetManager? = null,
    var config: OfflineTtsConfig
) {
    private var ptr: Long = 0L

    init {
        ptr = if (assetManager != null) newFromAsset(assetManager, config) else newFromFile(config)
        require(ptr != 0L) { "Gagal membuat OfflineTts. Periksa path model." }
    }

    fun sampleRate(): Int = getSampleRate(ptr)
    fun numSpeakers(): Int = getNumSpeakers(ptr)

    fun generate(text: String, sid: Int = 0, speed: Float = 1.0f): GeneratedAudio =
        generateImpl(ptr, text, sid, speed)

    fun generateWithCallback(
        text: String, sid: Int = 0, speed: Float = 1.0f,
        callback: (samples: FloatArray) -> Int
    ): GeneratedAudio = generateWithCallbackImpl(ptr, text, sid, speed, callback)

    fun release() {
        if (ptr != 0L) { delete(ptr); ptr = 0L }
    }

    protected fun finalize() { release() }

    private external fun newFromAsset(assetManager: AssetManager, config: OfflineTtsConfig): Long
    private external fun newFromFile(config: OfflineTtsConfig): Long
    private external fun delete(ptr: Long)
    private external fun getSampleRate(ptr: Long): Int
    private external fun getNumSpeakers(ptr: Long): Int
    private external fun generateImpl(ptr: Long, text: String, sid: Int, speed: Float): GeneratedAudio
    private external fun generateWithCallbackImpl(ptr: Long, text: String, sid: Int, speed: Float, callback: (FloatArray) -> Int): GeneratedAudio

    companion object {
        init { System.loadLibrary("sherpa-onnx-jni") }
    }
}