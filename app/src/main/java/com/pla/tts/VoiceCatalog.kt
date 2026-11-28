package com.pla.tts

data class VoiceEntry(val id:String, val displayName:String, val language:String, val langCode:String, val quality:String, val gender:String, val sizeMb:Int, val description:String, val hfRepo:String, val modelFileName:String, val configFileName:String, val sampleRate:Int=22050) {
    val modelUrl get()="https://huggingface.co/$hfRepo/resolve/main/$modelFileName"
    val configUrl get()="https://huggingface.co/$hfRepo/resolve/main/$configFileName"
    val tokensUrl get()="https://huggingface.co/$hfRepo/resolve/main/tokens.txt"
}

object VoiceCatalog {
    val ESPEAK_DATA_URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/espeak-ng-data.zip"
    val voices=listOf(
        VoiceEntry("id_ID-news_tts-medium","Indonesia — News Anchor","Bahasa Indonesia","ind","Medium 22kHz","Netral",60,"Suara pembaca berita bahasa Indonesia. Natural dan jelas.","csukuangfj/vits-piper-id_ID-news_tts-medium","id_ID-news_tts-medium.onnx","id_ID-news_tts-medium.onnx.json"),
        VoiceEntry("en_US-lessac-high","English US — Lessac High","English (US)","eng","High 22kHz","Female",110,"High-quality American English female voice.","csukuangfj/vits-piper-en_US-lessac-high","en_US-lessac-high.onnx","en_US-lessac-high.onnx.json"),
        VoiceEntry("en_US-amy-low","English US — Amy Low","English (US)","eng","Low 16kHz","Female",63,"Lightweight American English female. Fast.","csukuangfj/vits-piper-en_US-amy-low","en_US-amy-low.onnx","en_US-amy-low.onnx.json",16000),
        VoiceEntry("en_GB-alan-medium","English UK — Alan Medium","English (UK)","eng","Medium 22kHz","Male",63,"British English male voice. Clear.","csukuangfj/vits-piper-en_GB-alan-medium","en_GB-alan-medium.onnx","en_GB-alan-medium.onnx.json")
    )
    fun findById(id:String)=voices.find{it.id==id}
}