// Hands one UTF-8 command from the app thread to dev.bloodycocoon.MainActivity.call(byte[]).
#define _GNU_SOURCE
#include <dlfcn.h>
#include <jni.h>
#include <stddef.h>
#include <stdint.h>
#include <string.h>
#include <sys/auxv.h>
#include <sys/syscall.h>
#include <sys/utsname.h>
#include <unistd.h>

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

// Blood picks open(2) flags and the layout of struct stat by asking which CPU is running. An x86 emulator
// that translates ARM code names its own CPU, which is wrong for this library: it only ever runs as arm64.
// These two answer for this library alone; the rest of the process keeps using libc's.
__attribute__((visibility("hidden"))) int uname(struct utsname *name) {
    int result = (int)syscall(__NR_uname, name);
    if (result == 0) strcpy(name->machine, "aarch64");
    return result;
}

__attribute__((visibility("hidden"))) unsigned long getauxval(unsigned long type) {
    static unsigned long (*real)(unsigned long);
    if (type == AT_PLATFORM) return (unsigned long)"aarch64";
    if (!real) real = (unsigned long (*)(unsigned long))dlsym(RTLD_NEXT, "getauxval");
    return real ? real(type) : 0;
}
