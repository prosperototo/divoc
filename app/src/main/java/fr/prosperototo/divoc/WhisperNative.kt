package fr.prosperototo.divoc

object WhisperNative {

    init {
        System.loadLibrary("whisper_jni")
    }

    external fun initModel(modelPath: String): Long

    external fun transcribe(handle: Long, pcm: ShortArray): String

    external fun releaseModel(handle: Long)
}
