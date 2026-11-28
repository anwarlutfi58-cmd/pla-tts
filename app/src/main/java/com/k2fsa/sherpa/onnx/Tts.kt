package com.pla.tts

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig

class SherpaTtsEngine(private val ctx: Context) {
    private var tts: OfflineTts?=null; private var loadedId:String?=null
    private val settings=PlaSettings(ctx); private val normalizer=TextNormalizer(EmojiReader(ctx),settings); private val vm=VoiceManager(ctx)

    @Synchronized fun loadVoice(id:String):Boolean{
        if(loadedId==id&&tts!=null)return true;unload()
        if(!vm.isVoiceInstalled(id)||!vm.isEspeakReady())return false
        return try{tts=OfflineTts(config=OfflineTtsConfig(model=OfflineTtsModelConfig(vits=OfflineTtsVitsModelConfig(model=vm.getModelPath(id),tokens=vm.getTokensPath(id),dataDir=vm.espeakDir.absolutePath),numThreads=2),maxNumSentences=2));loadedId=id;true}catch(e:Throwable){Log.e("STE","load fail: ${e.message}");unload();false}
    }
    @Synchronized fun unload(){tts?.release();tts=null;loadedId=null}
    fun isLoaded()=tts!=null
    fun sampleRate()=tts?.sampleRate()?:22050

    fun synthesizeStreaming(text:String,onChunk:(FloatArray)->Boolean):Boolean{
        val eng=tts?:return false;val norm=normalizer.normalize(text);if(norm.isBlank())return false
        return try{eng.generateWithCallback(norm,0,settings.speed.coerceIn(0.5f,2.0f)){samples->val v=settings.volume;val shaped=if(v==1f)samples else FloatArray(samples.size){(samples[it]*v).coerceIn(-1f,1f)};if(onChunk(shaped))1 else 0};true}catch(e:Throwable){Log.e("STE","synth fail: ${e.message}");false}
    }
}