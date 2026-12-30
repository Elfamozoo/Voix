// JNI bridge between the Voix Android app and tinyasr (Apache-2.0).
#include <jni.h>
#include <string>
#include "tinyasr.h"

static std::string g_error;

extern "C" {

JNIEXPORT jint JNICALL
Java_com_illyes_voix_TinyAsr_version(JNIEnv *, jclass) {
    return (jint) tinyasr_version();
}

JNIEXPORT jstring JNICALL
Java_com_illyes_voix_TinyAsr_lastError(JNIEnv *env, jclass) {
    return env->NewStringUTF(g_error.c_str());
}

JNIEXPORT jlong JNICALL
Java_com_illyes_voix_TinyAsr_loadModel(JNIEnv *env, jclass, jstring asrPath, jstring vadPath, jstring paraPath) {
    const char *asr = env->GetStringUTFChars(asrPath, nullptr);
    const char *vad = env->GetStringUTFChars(vadPath, nullptr);
    char err[512] = {0};
    tinyasr_models *m = tinyasr_load_file(asr, vad, err, sizeof(err));
    env->ReleaseStringUTFChars(asrPath, asr);
    env->ReleaseStringUTFChars(vadPath, vad);
    if (!m) {
        g_error = err[0] ? err : "tinyasr_load failed";
        return 0;
    }
    if (paraPath) {
        const char *para = env->GetStringUTFChars(paraPath, nullptr);
        char perr[256] = {0};
        tinyasr_set_para_file(m, para, perr, sizeof(perr)); // optional: ignore failure
        env->ReleaseStringUTFChars(paraPath, para);
    }
    tinyasr_set_threads(m, 2);
    g_error.clear();
    return (jlong) (intptr_t) m;
}

JNIEXPORT void JNICALL
Java_com_illyes_voix_TinyAsr_freeModel(JNIEnv *, jclass, jlong model) {
    tinyasr_free((tinyasr_models *) (intptr_t) model);
}

JNIEXPORT jlong JNICALL
Java_com_illyes_voix_TinyAsr_newSession(JNIEnv *env, jclass, jlong model, jstring lang) {
    const char *l = env->GetStringUTFChars(lang, nullptr);
    char err[512] = {0};
    tinyasr_session *s = tinyasr_session_new((tinyasr_models *) (intptr_t) model, l, nullptr, 1, 0, err, sizeof(err));
    env->ReleaseStringUTFChars(lang, l);
    if (!s) {
        g_error = err[0] ? err : "tinyasr_session_new failed";
        return 0;
    }
    return (jlong) (intptr_t) s;
}

JNIEXPORT jstring JNICALL
Java_com_illyes_voix_TinyAsr_push(JNIEnv *env, jclass, jlong session, jfloatArray pcm, jint n) {
    jfloat *buf = env->GetFloatArrayElements(pcm, nullptr);
    const char *json = tinyasr_session_push((tinyasr_session *) (intptr_t) session, buf, (size_t) n);
    std::string out = json ? json : "[]";
    env->ReleaseFloatArrayElements(pcm, buf, JNI_ABORT);
    return env->NewStringUTF(out.c_str());
}

JNIEXPORT jstring JNICALL
Java_com_illyes_voix_TinyAsr_finish(JNIEnv *env, jclass, jlong session) {
    const char *json = tinyasr_session_finish((tinyasr_session *) (intptr_t) session);
    return env->NewStringUTF(json ? json : "[]");
}

JNIEXPORT void JNICALL
Java_com_illyes_voix_TinyAsr_setSessionContext(JNIEnv *env, jclass, jlong session, jstring terms) {
    const char *t = terms ? env->GetStringUTFChars(terms, nullptr) : nullptr;
    tinyasr_session_set_context((tinyasr_session *) (intptr_t) session, t, nullptr, nullptr, 0);
    if (t) env->ReleaseStringUTFChars(terms, t);
}

JNIEXPORT void JNICALL
Java_com_illyes_voix_TinyAsr_setFileContext(JNIEnv *env, jclass, jlong file, jstring terms) {
    const char *t = terms ? env->GetStringUTFChars(terms, nullptr) : nullptr;
    tinyasr_file_set_context((tinyasr_file *) (intptr_t) file, t, nullptr, nullptr, 0);
    if (t) env->ReleaseStringUTFChars(terms, t);
}

JNIEXPORT void JNICALL
Java_com_illyes_voix_TinyAsr_freeSession(JNIEnv *, jclass, jlong session) {
    tinyasr_session_free((tinyasr_session *) (intptr_t) session);
}

JNIEXPORT jlong JNICALL
Java_com_illyes_voix_TinyAsr_newFile(JNIEnv *env, jclass, jlong model, jstring lang) {
    const char *l = env->GetStringUTFChars(lang, nullptr);
    char err[512] = {0};
    tinyasr_file *f = tinyasr_file_new((tinyasr_models *) (intptr_t) model, l, 1, err, sizeof(err));
    env->ReleaseStringUTFChars(lang, l);
    if (!f) {
        g_error = err[0] ? err : "tinyasr_file_new failed";
        return 0;
    }
    return (jlong) (intptr_t) f;
}

JNIEXPORT void JNICALL
Java_com_illyes_voix_TinyAsr_pushFile(JNIEnv *env, jclass, jlong file, jfloatArray pcm, jint n) {
    jfloat *buf = env->GetFloatArrayElements(pcm, nullptr);
    tinyasr_file_push((tinyasr_file *) (intptr_t) file, buf, (size_t) n);
    env->ReleaseFloatArrayElements(pcm, buf, JNI_ABORT);
}

JNIEXPORT void JNICALL
Java_com_illyes_voix_TinyAsr_finishFile(JNIEnv *, jclass, jlong file) {
    tinyasr_file_finish((tinyasr_file *) (intptr_t) file);
}

JNIEXPORT jstring JNICALL
Java_com_illyes_voix_TinyAsr_nextFile(JNIEnv *env, jclass, jlong file) {
    const char *json = tinyasr_file_next((tinyasr_file *) (intptr_t) file);
    if (!json) return nullptr;
    return env->NewStringUTF(json);
}

JNIEXPORT jfloat JNICALL
Java_com_illyes_voix_TinyAsr_filePosition(JNIEnv *, jclass, jlong file) {
    return tinyasr_file_position((tinyasr_file *) (intptr_t) file);
}

JNIEXPORT void JNICALL
Java_com_illyes_voix_TinyAsr_freeFile(JNIEnv *, jclass, jlong file) {
    tinyasr_file_free((tinyasr_file *) (intptr_t) file);
}

} // extern "C"
