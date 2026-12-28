#include <jni.h>
#include <string.h>

#include "tinyasr.h"

#define JNI(name) Java_xyz_giuseppem99_dettato_Engine_##name

extern int dettato_speech(const tinyasr_session *);

JNIEXPORT jlong JNICALL
JNI(load)(JNIEnv *env, jclass cls, jstring model, jstring vad)
{
    const char *model_path = (*env)->GetStringUTFChars(env, model, NULL);
    if (!model_path) {
        return 0;
    }

    const char *vad_path = (*env)->GetStringUTFChars(env, vad, NULL);
    char err[256];
    tinyasr_models *models = NULL;

    if (vad_path) {
        models = tinyasr_load_file(model_path, vad_path, err, sizeof err);
        (*env)->ReleaseStringUTFChars(env, vad, vad_path);
    }
    (*env)->ReleaseStringUTFChars(env, model, model_path);

    if (models) {
        tinyasr_set_threads(models, 2);
    }
    return (jlong) models;
}

JNIEXPORT void JNICALL
JNI(unload)(JNIEnv *env, jclass cls, jlong models)
{
    tinyasr_free((tinyasr_models *) models);
}

JNIEXPORT jlong JNICALL
JNI(begin)(JNIEnv *env, jclass cls, jlong models)
{
    return (jlong) tinyasr_session_new((tinyasr_models *) models, "it", NULL, 4, 0, NULL, 0);
}

JNIEXPORT jboolean JNICALL
JNI(speech)(JNIEnv *env, jclass cls, jlong session)
{
    return dettato_speech((tinyasr_session *) session) != 0;
}

JNIEXPORT jbyteArray JNICALL
JNI(events)(JNIEnv *env, jclass cls, jlong session, jshortArray pcm, jint count)
{
    tinyasr_session *live = (tinyasr_session *) session;
    const char *json;

    if (pcm) {
        if (count <= 0 || count > 640 || count > (*env)->GetArrayLength(env, pcm)) {
            return NULL;
        }

        jshort samples[640];
        float buffer[640];

        (*env)->GetShortArrayRegion(env, pcm, 0, count, samples);
        for (int i = 0; i < count; i++) {
            buffer[i] = samples[i] / 32768.f;
        }
        json = tinyasr_session_push(live, buffer, count);
    } else {
        json = tinyasr_session_finish(live);
    }

    if (!json) {
        return NULL;
    }

    jsize length = strlen(json);
    jbyteArray data = (*env)->NewByteArray(env, length);
    if (data) {
        (*env)->SetByteArrayRegion(env, data, 0, length, (const jbyte *) json);
    }
    return data;
}

JNIEXPORT void JNICALL
JNI(end)(JNIEnv *env, jclass cls, jlong session)
{
    tinyasr_session_free((tinyasr_session *) session);
}
