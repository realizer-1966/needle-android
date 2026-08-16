// needle_jni.cpp
// JNI bridge between Kotlin and the statically-linked libneedle.a engine.
// The Android build links libneedle.a (arm64) at the NDK level; this file
// exposes needle_init / needle_complete / needle_reset / needle_load to Kotlin.
//
// IMPORTANT: libneedle.a is a C++ archive built with libc++ (NDK). It must be
// linked with the same C++ runtime. See CMakeLists.txt / the GitHub Actions
// workflow. The four C symbols below are the ONLY stable ABI we depend on;
// everything else is internal to the engine.

#include <jni.h>
#include <cstring>
#include <string>

// Pull in the exact C API surface shipped next to libneedle.a.
#include "needle.h"

extern "C" {

// ---- helpers --------------------------------------------------------------

static jstring to_jstring(JNIEnv *env, const std::string &s) {
    return env->NewStringUTF(s.c_str());
}

// Call needle_init; returns the engine's int rc directly.
JNIEXPORT jint JNICALL
Java_com_insytics_needle_NeedleEngine_nativeInit(
    JNIEnv *env, jobject /*thiz*/,
    jstring system_prompt, jstring tools_json, jstring tool_index_path) {

    const char *sys = system_prompt ? env->GetStringUTFChars(system_prompt, nullptr) : nullptr;
    const char *tools = tools_json ? env->GetStringUTFChars(tools_json, nullptr) : nullptr;
    const char *idx = tool_index_path ? env->GetStringUTFChars(tool_index_path, nullptr) : nullptr;

    int rc = needle_init(sys ? sys : "", tools ? tools : "", idx ? idx : nullptr);

    if (sys) env->ReleaseStringUTFChars(system_prompt, sys);
    if (tools) env->ReleaseStringUTFChars(tools_json, tools);
    if (idx) env->ReleaseStringUTFChars(tool_index_path, idx);
    return rc;
}

// Call needle_complete with an output buffer sized by Kotlin; return the JSON
// envelope as a String (or empty on failure).
JNIEXPORT jstring JNICALL
Java_com_insytics_needle_NeedleEngine_nativeComplete(
    JNIEnv *env, jobject /*thiz*/,
    jstring input, jint max_new_tokens, jint out_capacity) {

    const char *in = input ? env->GetStringUTFChars(input, nullptr) : "";
    int cap = out_capacity > 0 ? (int)out_capacity : 65536;
    std::string buf(static_cast<size_t>(cap), '\0');

    int rc = needle_complete(in, (int)max_new_tokens, &buf[0], cap);

    if (input) env->ReleaseStringUTFChars(input, in);
    if (rc < 0) return to_jstring(env, "");

    // The engine writes a NUL-terminated string into buf. Truncate at the
    // first NUL to avoid trailing garbage.
    size_t len = strnlen(buf.c_str(), cap);
    return to_jstring(env, buf.substr(0, len));
}

// Reset the conversation (keep tools loaded).
JNIEXPORT void JNICALL
Java_com_insytics_needle_NeedleEngine_nativeReset(JNIEnv * /*env*/, jobject /*thiz*/) {
    needle_reset();
}

// Load a .cact weights blob passed in as a byte array; returns the rc.
JNIEXPORT jint JNICALL
Java_com_insytics_needle_NeedleEngine_nativeLoad(
    JNIEnv *env, jobject /*thiz*/, jbyteArray cact) {

    if (!cact) return -1;
    jsize n = env->GetArrayLength(cact);
    if (n <= 0) return -1;

    jbyte *blob = env->GetByteArrayElements(cact, nullptr);
    int rc = needle_load(reinterpret_cast<const unsigned char *>(blob),
                         static_cast<unsigned long long>(n));
    env->ReleaseByteArrayElements(cact, blob, JNI_ABORT);
    return rc;
}

// Version helper (not part of the C ABI; purely informational for Kotlin).
JNIEXPORT jstring JNICALL
Java_com_insytics_needle_NeedleEngine_nativeVersion(JNIEnv *env, jobject /*thiz*/) {
    return to_jstring(env, "needle-engine-android/2.0.2");
}

} // extern "C"
