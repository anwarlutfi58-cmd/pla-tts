package com.pla.tts

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.GeneratedAudio
import com.k2fsa.sherpa.onnx.GenerationConfig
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

        if (id != VoiceCatalog.INDONESIA_ID) {
            Log.e(TAG, "Voice tidak dikenal: $id")
            return false
        }

        val vm = VoiceManager(context)
        val directory = vm.voiceDirectory

        if (!vm.hasFiles(id)) {
            Log.e(TAG, "File suara tidak lengkap")
            return false
        }

        return try {
            val configFile = File(directory, "${VoiceCatalog.MODEL_FILE}.json")

            if (!configFile.isFile) {
                Log.e(TAG, "Config model tidak ada: ${configFile.absolutePath}")
                return false
            }

            val configJson = JSONObject(configFile.readText())
            val inference = configJson.optJSONObject("inference")

            val espeakPath = vm.espeakDirectory.absolutePath

            val vits = OfflineTtsVitsModelConfig(
                model = vm.modelFile.absolutePath,
                lexicon = "",
                tokens = vm.tokensFile.absolutePath,
                dataDir = espeakPath,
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
                    numThreads = 1,
                    debug = false,
                    provider = "cpu"
                ),
                maxNumSentences = 1,
                silenceScale = 0.2f
            )

            Log.i(TAG, "Memuat model: ${vm.modelFile.absolutePath}")
            Log.i(TAG, "Memakai eSpeak: $espeakPath")

            val created = OfflineTts(
                assetManager = null,
                config = config
            )

            nativeSampleRate = created.sampleRate()

            if (nativeSampleRate <= 0) {
                nativeSampleRate = 22050
            }

            tts = created
            loadedId = id

            Log.i(TAG, "Model berhasil dimuat. Sample rate: $nativeSampleRate")
            true
        } catch (error: Throwable) {
            Log.e(TAG, "Gagal memuat model", error)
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

        val cleanText = text.trim()
        if (cleanText.isBlank()) return true

        val engine = tts ?: return false

        return try {
            val safeSpeed = speechRate.coerceIn(0.5f, 2.0f)
            val safePitch = pitch.coerceIn(0.5f, 2.0f)

            var sentAnyAudio = false
            var outputFailed = false
            var totalSamples = 0
            var resultSampleRate = nativeSampleRate

            val pieces = splitForLowRam(cleanText)

            for (piece in pieces) {
                if (piece.isBlank()) continue
                if (outputFailed) break

                val generationConfig = GenerationConfig(
                    sid = 0,
                    speed = safeSpeed,
                    silenceScale = 0.2f
                )

                val audio: GeneratedAudio = engine.generateWithConfigAndCallback(
                    text = piece,
                    config = generationConfig
                ) { samples ->
                    if (samples.isEmpty()) {
                        1
                    } else {
                        totalSamples += samples.size

                        val processed = if (abs(safePitch - 1.0f) < 0.01f) {
                            samples
                        } else {
                            resamplePitch(samples, safePitch)
                        }

                        val ok = emitFloatSamples(processed, emit)

                        if (ok) {
                            sentAnyAudio = true
                            1
                        } else {
                            outputFailed = true
                            0
                        }
                    }
                }

                if (audio.sampleRate > 0) {
                    resultSampleRate = audio.sampleRate
                    nativeSampleRate = audio.sampleRate
                }

                if (outputFailed) break
            }

            if (sentAnyAudio && !outputFailed) {
                runCatching {
                    VoiceManager(context).markTested(
                        sampleRate = resultSampleRate,
                        sampleCount = totalSamples
                    )
                }.onFailure {
                    Log.w(TAG, "Gagal menulis tanda tes berhasil", it)
                }

                Log.i(TAG, "Sintesis selesai. Total sampel: $totalSamples")
                true
            } else {
                Log.e(TAG, "Tidak ada audio yang berhasil dikirim")
                false
            }
        } catch (error: Throwable) {
            Log.e(TAG, "Gagal menghasilkan suara", error)
            false
        }
    }

    fun sampleRate(): Int = nativeSampleRate

    private fun emitFloatSamples(
        samples: FloatArray,
        emit: (ByteArray) -> Boolean
    ): Boolean {
        if (samples.isEmpty()) return true

        val maxSamplesPerChunk = 2048
        var offset = 0

        while (offset < samples.size) {
            val count = minOf(maxSamplesPerChunk, samples.size - offset)
            val pcm = ByteArray(count * 2)
            val buffer = ByteBuffer
                .wrap(pcm)
                .order(ByteOrder.LITTLE_ENDIAN)

            for (i in 0 until count) {
                val sample = samples[offset + i]
                val value = (sample.coerceIn(-1.0f, 1.0f) * 32767.0f)
                    .roundToInt()
                    .coerceIn(-32768, 32767)

                buffer.putShort(value.toShort())
            }

            if (!emit(pcm)) return false

            offset += count
        }

        return true
    }

    private fun splitForLowRam(text: String): List<String> {
        val result = mutableListOf<String>()
        val sentences = text
            .replace("\n", " ")
            .split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        for (sentence in sentences.ifEmpty { listOf(text) }) {
            if (sentence.length <= 160) {
                result.add(sentence)
            } else {
                result.addAll(splitLongSentence(sentence, 160))
            }
        }

        return result
    }

    private fun splitLongSentence(text: String, maxLength: Int): List<String> {
        val result = mutableListOf<String>()
        val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }

        val builder = StringBuilder()

        for (word in words) {
            if (builder.isNotEmpty() && builder.length + 1 + word.length > maxLength) {
                result.add(builder.toString())
                builder.clear()
            }

            if (builder.isNotEmpty()) builder.append(' ')
            builder.append(word)

            if (builder.length >= maxLength) {
                result.add(builder.toString())
                builder.clear()
            }
        }

        if (builder.isNotEmpty()) {
            result.add(builder.toString())
        }

        return result
    }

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

    @Synchronized
    fun unload() {
        runCatching {
            tts?.free()
        }.onFailure {
            Log.w(TAG, "Gagal melepas model", it)
        }

        tts = null
        loadedId = null
    }

    companion object {
        private const val TAG = "PLA_TTS"
    }
}