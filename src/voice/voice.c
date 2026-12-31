#include <android/asset_manager_jni.h>
#include <jni.h>
#include <string.h>
#include "tinyasr.h"

#define JNI(name) JNIEXPORT JNICALL Java_com_krablante_darkseek_TinyAsr_##name

jlong JNI(load)(JNIEnv *env, jobject self, jobject assets) {
    AAssetManager *manager = AAssetManager_fromJava(env, assets);
    AAsset *asr = AAssetManager_open(manager, "en-ru-uk.tzf", AASSET_MODE_BUFFER);
    AAsset *vad = AAssetManager_open(manager, "silero_vad.onnx", AASSET_MODE_BUFFER);
    tinyasr_models *models = NULL;
    if (asr && vad) {
        models = tinyasr_load(AAsset_getBuffer(asr), AAsset_getLength(asr),
                              AAsset_getBuffer(vad), AAsset_getLength(vad), NULL, 0);
    }
    if (asr) AAsset_close(asr);
    if (vad) AAsset_close(vad);
    return (intptr_t)models;
}

jlong JNI(start)(JNIEnv *env, jobject self, jlong models, jstring language) {
    const char *code = (*env)->GetStringUTFChars(env, language, NULL);
    if (!code) return 0;
    tinyasr_session *s = tinyasr_session_new((void *)(intptr_t)models, code, NULL, 0, 0, NULL, 0);
    (*env)->ReleaseStringUTFChars(env, language, code);
    return (intptr_t)s;
}

// A null block flushes the full-context pass. Keep UTF-8 intact across JNI.
jbyteArray JNI(decode)(JNIEnv *env, jobject self, jlong session, jshortArray block, jint count) {
    const char *events;
    if (block) {
        jshort samples[1600];
        float pcm[1600];
        if (count < 0 || count > 1600) return NULL;
        (*env)->GetShortArrayRegion(env, block, 0, count, samples);
        if ((*env)->ExceptionCheck(env)) return NULL;
        for (int i = 0; i < count; i++) pcm[i] = samples[i] / 32768.f;
        events = tinyasr_session_push((void *)(intptr_t)session, pcm, count);
    } else {
        events = tinyasr_session_finish((void *)(intptr_t)session);
    }
    if (!events) return NULL;
    jsize len = strlen(events);
    jbyteArray bytes = (*env)->NewByteArray(env, len);
    if (bytes) (*env)->SetByteArrayRegion(env, bytes, 0, len, (const jbyte *)events);
    return bytes;
}

void JNI(end)(JNIEnv *env, jobject self, jlong session) { tinyasr_session_free((void *)(intptr_t)session); }
void JNI(unload)(JNIEnv *env, jobject self, jlong models) { tinyasr_free((void *)(intptr_t)models); }
