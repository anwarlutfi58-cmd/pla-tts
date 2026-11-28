package com.pla.tts

import android.content.Context
import android.util.Log

class SherpaTtsEngine(private val ctx: Context) {

    private var tts: OfflineTts? = null
    private var loadedVoiceId: String? = null
    private val settings = PlaSettings(ctx)
    private val normalizer = TextNormalizer(EmojiReader(ctx), settings)
    private val vm = VoiceManager(ctx)

    @Synchronized
    fun loadVoice(voiceId: String): Boolean {
        if (loadedVoiceId == voiceId && tts != null) return true
        unload()
        if (!vm.isVoiceInstalled(voiceId) || !vm.isEspeakReady()) return false
        return try {
            val config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(
                        model = vm.getModelPath(voiceId),
                        tokens = vm.getTokensPath(voiceId),
                        dataDir = vm.espeakDir.absolutePath,
                        noiseScale = 0.667f,
                        noiseScaleW = 0.8f,
                        lengthScale = 1.0f
                    ),
                    numThreads = 2,
                    debug = false,
                    provider = "cpu"
                ),
                maxNumSentences = 2,
                silenceScale = 0.2f
            )
            tts = OfflineTts(config = config)
            loadedVoiceId = voiceId
            Log.i("SherpaTtsEngine", "Voice dimuat: $voiceId, sampleRate=${tts!!.sampleRate()}")
            true
        } catch (e: Throwable) {
            Log.e("SherpaTtsEngine", "Gagal muat voice: ${e.message}")
            unload()
            false
        }
    }

    @Synchronized
    fun unload() {
        tts?.release()
        tts = null
        loadedVoiceId = null
    }

    fun isLoaded(): Boolean = tts != null

    fun sampleRate(): Int = tts?.sampleRate() ?: 22050

    fun synthesize(text: String): FloatArray {
        val engine = tts ?: return FloatArray(0)
        val normalized = normalizer.normalize(text)
        if (normalized.isBlank()) return FloatArray(0)
        val speed = settings.speed.coerceIn(0.5f, 2.0f)
        return try {
            val audio = engine.generate(normalized, sid = 0, speed = speed)
            applyVolume(audio.samples, settings.volume)
        } catch (e: Throwable) {
            Log.e("SherpaTtsEngine", "Gagal synth: ${e.message}")
            FloatArray(0)
        }
    }

    fun synthesizeStreaming(text: String, onChunk: (FloatArray) -> Boolean): Boolean {
        val engine = tts ?: return false
        val normalized = normalizer.normalize(text)
        if (normalized.isBlank()) return false
        val speed = settings.speed.coerceIn(0.5f, 2.0f)
        val vol = settings.volume
        return try {
            engine.generateWithCallback(normalized, sid = 0, speed = speed) { samples ->
                val shaped = applyVolume(samples, vol)
                if (onChunk(shaped)) 1 else 0
            }
            true
        } catch (e: Throwable) {
            Log.e("SherpaTtsEngine", "Gagal streaming synth: ${e.message}")
            false
        }
    }

    private fun applyVolume(samples: FloatArray, vol: Float): FloatArray {
        if (vol == 1.0f) return samples
        val v = vol.coerceIn(0f, 2f)
        return FloatArray(samples.size) { (samples[it] * v).coerceIn(-1f, 1f) }
    }
}