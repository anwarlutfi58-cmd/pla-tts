package com.pla.tts

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.GeneratedAudio
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt

class TtsEngine(private val context: Context) {
    private var tts: OfflineTts? = null
    private var loadedId: String? = null
    private var nativeSampleRate = 22050

    @Synchronized
    fun load(id: String): Boolean {
        if (id == loadedId && tts != null) return true

        unload()

        if (id != VoiceCatalog.INDONESIA_ID) return false

        val vm = VoiceManager(context)
        val directory = vm.voiceDirectory

        if (!vm.hasFiles(id)) {
            Log.e("PLA_TTS", "File suara tidak lengkap")
            return false
        }

        return try {
            val configPath =
                "${directory.absolutePath}/${VoiceCatalog.MODEL_FILE}.json"

            val configJson = JSONObject(File(configPath).readText())
            val inference = configJson.optJSONObject("inference")

            val vits = OfflineTtsVitsModelConfig(
                model = vm.modelFile.absolutePath,
                lexicon = "",
                tokens = vm.tokensFile.absolutePath,
                dataDir = vm.espeakDirectory.absolutePath,
                noiseScale = inference
                    ?.optDouble("noise_scale", 0.667)
                    ?.toFloat() ?: 0.667f,
                noiseScaleW = inference
                    ?.optDouble("noise_w", 0.8)
                    ?.toFloat() ?: 0.8f,
                lengthScale = inference
                    ?.optDouble("length_scale", 1.0)
                    ?.toFloat() ?: 1.0f
            )

            val config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    vits = vits,
                    numThreads = 2,
                    debug = false,
                    provider = "cpu"
                ),
                maxNumSentences = 2,
                silenceScale = 0.2f
            )

            val created = OfflineTts(
                assetManager = null,
                config = config
            )

            nativeSampleRate = created.sampleRate()
            tts = created
            loadedId = id

            Log.i(
                "PLA_TTS",
                "Model dimuat, sample rate $nativeSampleRate"
            )
            true
        } catch (error: Throwable) {
            Log.e("PLA_TTS", "Gagal memuat model", error)
            unload()
            false
        }
    }

    @Synchronized
    fun synthesize(
        id: String,
        text: String,
        speechRate: Float,
        pitch: Float,
        emit: (ByteArray) -> Boolean
    ): Boolean {
        if (!load(id)) return false
        if (text.isBlank()) return true

        val engine = tts ?: return false

        return try {
            val safeSpeed = speechRate.coerceIn(0.5f, 2.0f)
            val safePitch = pitch.coerceIn(0.5f, 2.0f)

            val audio: GeneratedAudio = engine.generate(
                text = text.take(4000),
                sid = 0,
                speed = safeSpeed
            )

            if (audio.samples.isEmpty()) {
                Log.e("PLA_TTS", "Model tidak menghasilkan sampel")
                return false
            }

            val samples = if (abs(safePitch - 1.0f) < 0.01f) {
                audio.samples
            } else {
                resamplePitch(audio.samples, safePitch)
            }

            val pcm = floatToPcm(samples)
            val chunkSize = 8192
            var offset = 0

            while (offset < pcm.size) {
                val length = minOf(chunkSize, pcm.size - offset)
                val chunk = pcm.copyOfRange(offset, offset + length)

                if (!emit(chunk)) return false
                offset += length
            }

            VoiceManager(context).markTested(
                sampleRate = audio.sampleRate,
                sampleCount = audio.samples.size
            )

            true
        } catch (error: Throwable) {
            Log.e("PLA_TTS", "Gagal menghasilkan suara", error)
            false
        }
    }

    fun sampleRate(): Int = nativeSampleRate

    private fun resamplePitch(
        input: FloatArray,
        pitch: Float
    ): FloatArray {
        if (input.isEmpty()) return input

        val outputLength = (input.size / pitch)
            .roundToInt()
            .coerceAtLeast(1)

        return FloatArray(outputLength) { index ->
            val position = index * pitch
            val left = position.toInt().coerceIn(0, input.lastIndex)
            val right = (left + 1).coerceIn(0, input.lastIndex)
            val fraction = position - left

            input[left] * (1.0f - fraction) +
                input[right] * fraction
        }
    }

    private fun floatToPcm(input: FloatArray): ByteArray {
        val output = ByteArray(input.size * 2)
        val buffer = ByteBuffer
            .wrap(output)
            .order(ByteOrder.LITTLE_ENDIAN)

        input.forEach { sample ->
            val value = (sample.coerceIn(-1.0f, 1.0f) * 32767.0f)
                .roundToInt()
                .coerceIn(-32768, 32767)

            buffer.putShort(value.toShort())
        }

        return output
    }

    @Synchronized
    fun unload() {
        runCatching { tts?.free() }
        tts = null
        loadedId = null
    }
}