// Hands one UTF-8 command from the app thread to dev.bloodycocoon.MainActivity.call(byte[]).
#include <jni.h>
#include <stddef.h>
#include <stdint.h>

static JavaVM *vm;
static jclass activity;
static jmethodID call;

// Runs inside JNI_OnLoad, where FindClass sees the app's classes.
void bloody_bind(uint64_t java_vm) {
    JNIEnv *env;
    vm = (JavaVM *)(uintptr_t)java_vm;
    if ((*vm)->GetEnv(vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) return;
    jclass found = (*env)->FindClass(env, "dev/bloodycocoon/MainActivity");
    if (!found) { (*env)->ExceptionClear(env); return; }
    activity = (*env)->NewGlobalRef(env, found);
    call = (*env)->GetStaticMethodID(env, activity, "call", "([B)V");
}

void bloody_call(const uint8_t *data, size_t len) {
    JNIEnv *env;
    if (!vm || !call || (*vm)->GetEnv(vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) return;
    jbyteArray bytes = (*env)->NewByteArray(env, (jsize)len);
    if (!bytes) { (*env)->ExceptionClear(env); return; }
    (*env)->SetByteArrayRegion(env, bytes, 0, (jsize)len, (const jbyte *)data);
    (*env)->CallStaticVoidMethod(env, activity, call, bytes);
    if ((*env)->ExceptionCheck(env)) { (*env)->ExceptionDescribe(env); (*env)->ExceptionClear(env); }
    (*env)->DeleteLocalRef(env, bytes);
}
