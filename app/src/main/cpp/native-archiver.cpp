#include <jni.h>
#include <android/log.h>
#include <zlib.h>

#include <atomic>
#include <chrono>
#include <cstdint>
#include <cstring>
#include <fstream>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

#define LOG_TAG "ArchiverYV-Native"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {
std::atomic<bool> g_cancel_requested{false};
std::atomic<bool> g_pause_requested{false};

std::string jstringToString(JNIEnv* env, jstring jstr) {
    if (!jstr) return "";
    const char* chars = env->GetStringUTFChars(jstr, nullptr);
    if (!chars) return "";
    std::string result(chars);
    env->ReleaseStringUTFChars(jstr, chars);
    return result;
}

void invokeProgressCallback(
    JNIEnv* env,
    jobject callback,
    jmethodID methodId,
    jlong processedBytes,
    jlong totalBytes,
    const std::string& currentEntry
) {
    if (!callback || !methodId) return;
    jstring jEntry = env->NewStringUTF(currentEntry.c_str());
    env->CallVoidMethod(callback, methodId, processedBytes, totalBytes, jEntry);
    if (jEntry) env->DeleteLocalRef(jEntry);
}
} // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_NativeArchiveBridge_nativeEngineVersion(
    JNIEnv* env,
    jobject /* thiz */
) {
    std::string info = "Archiver-YV C++17 Native Bridge (zlib " + std::string(zlibVersion()) +
                       ", HW threads: " + std::to_string(std::thread::hardware_concurrency()) + ")";
    return env->NewStringUTF(info.c_str());
}

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeArchiveBridge_nativeRequestCancel(
    JNIEnv* /* env */,
    jobject /* thiz */,
    jboolean cancel
) {
    g_cancel_requested.store(cancel == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeArchiveBridge_nativeRequestPause(
    JNIEnv* /* env */,
    jobject /* thiz */,
    jboolean pause
) {
    g_pause_requested.store(pause == JNI_TRUE);
}

/**
 * High-speed native CRC32 calculation using zlib hardware-accelerated crc32().
 */
JNIEXPORT jlong JNICALL
Java_com_example_nativebridge_NativeArchiveBridge_nativeComputeCrc32(
    JNIEnv* env,
    jobject /* thiz */,
    jstring filePath
) {
    const std::string path = jstringToString(env, filePath);
    std::ifstream in(path, std::ios::binary);
    if (!in.is_open()) {
        LOGE("Cannot open file for CRC32: %s", path.c_str());
        return -1L;
    }

    constexpr size_t kBufferSize = 1024 * 256; // 256 KB buffered IO
    std::vector<char> buffer(kBufferSize);
    uLong crc = crc32(0L, Z_NULL, 0);

    while (in.good()) {
        in.read(buffer.data(), static_cast<std::streamsize>(kBufferSize));
        const std::streamsize bytesRead = in.gcount();
        if (bytesRead > 0) {
            crc = crc32(crc, reinterpret_cast<const Bytef*>(buffer.data()), static_cast<uInt>(bytesRead));
        }
    }
    return static_cast<jlong>(crc);
}

/**
 * Native streaming GZIP (.gz) compression using zlib with multi-stage progress callback.
 */
JNIEXPORT jint JNICALL
Java_com_example_nativebridge_NativeArchiveBridge_nativeCompressGzip(
    JNIEnv* env,
    jobject /* thiz */,
    jstring sourcePath,
    jstring destGzPath,
    jint level,
    jobject callback
) {
    g_cancel_requested.store(false);
    g_pause_requested.store(false);

    const std::string src = jstringToString(env, sourcePath);
    const std::string dst = jstringToString(env, destGzPath);

    std::ifstream in(src, std::ios::binary | std::ios::ate);
    if (!in.is_open()) return -1;
    const jlong totalBytes = static_cast<jlong>(in.tellg());
    in.seekg(0, std::ios::beg);

    std::string mode = "wb" + std::to_string(std::max(0, std::min(9, static_cast<int>(level))));
    gzFile out = gzopen(dst.c_str(), mode.c_str());
    if (!out) return -2;

    jmethodID onProgress = nullptr;
    if (callback) {
        jclass cls = env->GetObjectClass(callback);
        onProgress = env->GetMethodID(cls, "onProgress", "(JJLjava/lang/String;)V");
        env->DeleteLocalRef(cls);
    }

    constexpr size_t kBufSize = 1024 * 256;
    std::vector<char> buf(kBufSize);
    jlong processed = 0;

    while (in.good()) {
        if (g_cancel_requested.load()) {
            gzclose(out);
            std::remove(dst.c_str());
            return -99; // Cancelled
        }
        while (g_pause_requested.load() && !g_cancel_requested.load()) {
            std::this_thread::sleep_for(std::chrono::milliseconds(50));
        }

        in.read(buf.data(), static_cast<std::streamsize>(kBufSize));
        const auto count = static_cast<int>(in.gcount());
        if (count <= 0) break;

        if (gzwrite(out, buf.data(), static_cast<unsigned int>(count)) <= 0) {
            gzclose(out);
            return -3;
        }
        processed += count;
        invokeProgressCallback(env, callback, onProgress, processed, totalBytes, src);
    }

    gzclose(out);
    LOGI("Native GZIP completed: %s -> %s (%lld bytes)", src.c_str(), dst.c_str(), static_cast<long long>(processed));
    return 0;
}

/**
 * Native streaming GZIP (.gz) decompression using zlib.
 */
JNIEXPORT jint JNICALL
Java_com_example_nativebridge_NativeArchiveBridge_nativeDecompressGzip(
    JNIEnv* env,
    jobject /* thiz */,
    jstring gzPath,
    jstring destPath,
    jobject callback
) {
    g_cancel_requested.store(false);
    const std::string src = jstringToString(env, gzPath);
    const std::string dst = jstringToString(env, destPath);

    gzFile in = gzopen(src.c_str(), "rb");
    if (!in) return -1;

    std::ofstream out(dst, std::ios::binary);
    if (!out.is_open()) {
        gzclose(in);
        return -2;
    }

    jmethodID onProgress = nullptr;
    if (callback) {
        jclass cls = env->GetObjectClass(callback);
        onProgress = env->GetMethodID(cls, "onProgress", "(JJLjava/lang/String;)V");
        env->DeleteLocalRef(cls);
    }

    constexpr size_t kBufSize = 1024 * 256;
    std::vector<char> buf(kBufSize);
    jlong processed = 0;

    while (true) {
        if (g_cancel_requested.load()) {
            gzclose(in);
            out.close();
            std::remove(dst.c_str());
            return -99;
        }
        const int readBytes = gzread(in, buf.data(), static_cast<unsigned int>(kBufSize));
        if (readBytes < 0) {
            gzclose(in);
            return -3;
        }
        if (readBytes == 0) break;

        out.write(buf.data(), readBytes);
        processed += readBytes;
        invokeProgressCallback(env, callback, onProgress, processed, processed, dst);
    }

    gzclose(in);
    out.close();
    return 0;
}

} // extern "C"
