package com.pla.tts

import android.content.res.AssetManager

data class OfflineTtsVitsModelConfig(var model: String="", var lexicon: String="", var tokens: String="", var dataDir: String="", var dictDir: String="", var noiseScale: Float=0.667f, var noiseScaleW: Float=0.8f, var lengthScale: Float=1.0f)
data class OfflineTtsModelConfig(var vits: OfflineTtsVitsModelConfig=OfflineTtsVitsModelConfig(), var numThreads: Int=2, var debug: Boolean=false, var provider: String="cpu")
data class OfflineTtsConfig(var model: OfflineTtsModelConfig=OfflineTtsModelConfig(), var ruleFsts: String="", var ruleFars: String="", var maxNumSentences: Int=2, var silenceScale: Float=0.2f)

class GeneratedAudio(val samples: FloatArray, val sampleRate: Int) {
    fun save(f: String): Boolean = saveImpl(f, samples, sampleRate)
    private external fun saveImpl(f: String, s: FloatArray, sr: Int): Boolean
}

class OfflineTts(assetManager: AssetManager?=null, var config: OfflineTtsConfig) {
    private var ptr: Long = 0L
    init { ptr = if (assetManager!=null) newFromAsset(assetManager,config) else newFromFile(config); require(ptr!=0L){"Gagal buat OfflineTts"} }
    fun sampleRate(): Int = getSampleRate(ptr)
    fun numSpeakers(): Int = getNumSpeakers(ptr)
    fun generate(text: String, sid: Int=0, speed: Float=1.0f): GeneratedAudio = generateImpl(ptr,text,sid,speed)
    fun generateWithCallback(text: String, sid: Int=0, speed: Float=1.0f, cb: (FloatArray)->Int): GeneratedAudio = generateWithCallbackImpl(ptr,text,sid,speed,cb)
    fun release() { if(ptr!=0L){delete(ptr);ptr=0L} }
    protected fun finalize() { release() }
    private external fun newFromAsset(am: AssetManager, c: OfflineTtsConfig): Long
    private external fun newFromFile(c: OfflineTtsConfig): Long
    private external fun delete(p: Long)
    private external fun getSampleRate(p: Long): Int
    private external fun getNumSpeakers(p: Long): Int
    private external fun generateImpl(p: Long, t: String, s: Int, sp: Float): GeneratedAudio
    private external fun generateWithCallbackImpl(p: Long, t: String, s: Int, sp: Float, cb: (FloatArray)->Int): GeneratedAudio
    companion object { init { System.loadLibrary("sherpa-onnx-jni") } }
}