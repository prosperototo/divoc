#include <jni.h>

#include <string>
#include <thread>
#include <vector>

#include "whisper.h"

extern "C" JNIEXPORT jlong JNICALL
Java_fr_prosperototo_divoc_WhisperNative_initModel(
    JNIEnv *env, jobject, jstring modelPath) {
    const char *path = env->GetStringUTFChars(modelPath, nullptr);
    whisper_context_params cparams = whisper_context_default_params();
    whisper_context *ctx = whisper_init_from_file_with_params(path, cparams);
    env->ReleaseStringUTFChars(modelPath, path);
    return reinterpret_cast<jlong>(ctx);
}

extern "C" JNIEXPORT jstring JNICALL
Java_fr_prosperototo_divoc_WhisperNative_transcribe(
    JNIEnv *env, jobject, jlong handle, jshortArray pcm) {
    whisper_context *ctx = reinterpret_cast<whisper_context *>(handle);
    if (ctx == nullptr) {
        return env->NewStringUTF("");
    }

    jsize count = env->GetArrayLength(pcm);
    jshort *samples = env->GetShortArrayElements(pcm, nullptr);
    if (samples == nullptr) {
        return env->NewStringUTF("");
    }
    std::vector<float> pcmf(static_cast<size_t>(count));
    for (jsize i = 0; i < count; i++) {
        pcmf[static_cast<size_t>(i)] = static_cast<float>(samples[i]) / 32768.0f;
    }
    env->ReleaseShortArrayElements(pcm, samples, JNI_ABORT);

    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.language = "fr";
    params.translate = false;
    int hw_threads = (int)std::thread::hardware_concurrency();
    params.n_threads = hw_threads > 8 ? 8 : (hw_threads > 0 ? hw_threads : 4);
    params.print_progress = false;
    params.print_realtime = false;
    params.print_timestamps = false;

    int result = whisper_full(ctx, params, pcmf.data(), count);
    if (result != 0) {
        return env->NewStringUTF("");
    }

    std::string text;
    const int segments = whisper_full_n_segments(ctx);
    for (int i = 0; i < segments; i++) {
        const char *segment = whisper_full_get_segment_text(ctx, i);
        if (segment != nullptr) {
            text += segment;
        }
    }
    return env->NewStringUTF(text.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_fr_prosperototo_divoc_WhisperNative_releaseModel(
    JNIEnv *, jobject, jlong handle) {
    whisper_context *ctx = reinterpret_cast<whisper_context *>(handle);
    if (ctx != nullptr) {
        whisper_free(ctx);
    }
}
