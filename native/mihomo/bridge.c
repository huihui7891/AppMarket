#include <jni.h>
#include <stdlib.h>
#include "_cgo_export.h"

JNIEXPORT jint JNICALL
Java_com_app_market_data_clash_MihomoNative_nativeApiVersion(JNIEnv *env, jobject self) {
    return 1;
}

JNIEXPORT jstring JNICALL
Java_com_app_market_data_clash_MihomoNative_nativeVersion(JNIEnv *env, jobject self) {
    char *version = AppMarketCoreVersion();
    jstring result = (*env)->NewStringUTF(env, version);
    free(version);
    return result;
}

JNIEXPORT jstring JNICALL
Java_com_app_market_data_clash_MihomoNative_nativeStart(
        JNIEnv *env, jobject self, jstring directory, jstring configPath) {
    const char *dir = (*env)->GetStringUTFChars(env, directory, NULL);
    if (dir == NULL) return NULL;
    const char *path = (*env)->GetStringUTFChars(env, configPath, NULL);
    if (path == NULL) {
        (*env)->ReleaseStringUTFChars(env, directory, dir);
        return NULL;
    }
    char *message = AppMarketCoreStart((char *)dir, (char *)path);
    (*env)->ReleaseStringUTFChars(env, configPath, path);
    (*env)->ReleaseStringUTFChars(env, directory, dir);
    jstring result = (*env)->NewStringUTF(env, message);
    free(message);
    return result;
}

JNIEXPORT jstring JNICALL
Java_com_app_market_data_clash_MihomoNative_nativeStop(JNIEnv *env, jobject self) {
    char *message = AppMarketCoreStop();
    jstring result = (*env)->NewStringUTF(env, message);
    free(message);
    return result;
}
