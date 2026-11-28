package com.pla.tts

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

class VoiceManager(private val ctx: Context) {
    private val voicesDir get()=File(ctx.filesDir,"voices").apply{mkdirs()}
    val espeakDir get()=File(ctx.filesDir,"espeak-ng-data")
    fun isEspeakReady()=espeakDir.exists()&&espeakDir.isDirectory&&(espeakDir.list()?.size?:0)>5
    fun voiceDir(id:String)=File(voicesDir,id)
    fun isVoiceInstalled(id:String):Boolean{val e=VoiceCatalog.findById(id)?:return false;val d=voiceDir(id);return File(d,e.modelFileName).exists()&&File(d,e.modelFileName).length()>1024&&File(d,"tokens.txt").exists()}
    fun installedVoices()=VoiceCatalog.voices.filter{isVoiceInstalled(it.id)}
    fun deleteVoice(id:String){voiceDir(id).deleteRecursively()}
    fun getModelPath(id:String)=File(voiceDir(id),VoiceCatalog.findById(id)!!.modelFileName).absolutePath
    fun getTokensPath(id:String)=File(voiceDir(id),"tokens.txt").absolutePath

    suspend fun ensureEspeakData(onProgress:(Int)->Unit):Boolean=withContext(Dispatchers.IO){
        if(isEspeakReady())return@withContext true
        try{val tmp=File(ctx.cacheDir,"espeak.zip");downloadFile(VoiceCatalog.ESPEAK_DATA_URL,tmp){onProgress(it/2)};espeakDir.mkdirs()
            ZipInputStream(tmp.inputStream().buffered()).use{zis->var ent=zis.nextEntry;while(ent!=null){val nm=ent.name.removePrefix("espeak-ng-data/");if(nm.isNotEmpty()){val f=File(espeakDir,nm);if(ent.isDirectory)f.mkdirs()else{f.parentFile?.mkdirs();FileOutputStream(f).use{zis.copyTo(it)}}};zis.closeEntry();ent=zis.nextEntry}};tmp.delete();onProgress(50);isEspeakReady()
        }catch(e:Exception){Log.e("VM","espeak fail: ${e.message}");false}
    }

    suspend fun downloadVoice(id:String,onProgress:(Int)->Unit):Boolean=withContext(Dispatchers.IO){
        val e=VoiceCatalog.findById(id)?:return@withContext false;val d=voiceDir(id).apply{mkdirs()}
        try{if(!isEspeakReady()){if(!ensureEspeakData{onProgress(it)})return@withContext false};onProgress(50)
            downloadFile(e.modelUrl,File(d,e.modelFileName)){onProgress(50+it*40/100)};downloadFile(e.configUrl,File(d,e.configFileName)){};downloadFile(e.tokensUrl,File(d,"tokens.txt")){};onProgress(100);isVoiceInstalled(id)
        }catch(ex:Exception){Log.e("VM","dl fail: ${ex.message}");d.deleteRecursively();false}
    }

    private fun downloadFile(urlStr:String,target:File,onProgress:(Int)->Unit){
        var cur=urlStr;var redir=0;var conn:HttpURLConnection
        while(true){conn=(URL(cur).openConnection()as HttpURLConnection).apply{connectTimeout=30000;readTimeout=60000;instanceFollowRedirects=false;setRequestProperty("User-Agent","PlaTTS/1.0")};val code=conn.responseCode
            if(code in listOf(301,302,307,308)){val loc=conn.getHeaderField("Location")?:throw RuntimeException("No Location");cur=if(loc.startsWith("/"))"https://huggingface.co$loc" else loc;conn.disconnect();if(++redir>8)throw RuntimeException("Too many redirects");continue};break}
        try{if(conn.responseCode!in 200..299)throw RuntimeException("HTTP ${conn.responseCode}");val total=conn.contentLengthLong;var dl=0L;target.parentFile?.mkdirs()
            conn.inputStream.buffered().use{inp->FileOutputStream(target).use{out->val buf=ByteArray(65536);while(true){val n=inp.read(buf);if(n<0)break;out.write(buf,0,n);dl+=n;if(total>0)onProgress((dl*100/total).toInt())}}}
        }finally{conn.disconnect()}
    }
}