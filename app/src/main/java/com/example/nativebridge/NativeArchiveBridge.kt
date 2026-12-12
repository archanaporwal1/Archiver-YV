package com.example.nativebridge

import androidx.annotation.Keep

@Keep
fun interface NativeProgressCallback {
    fun onProgress(processedBytes: Long, totalBytes: Long, currentEntry: String)
}

object NativeArchiveBridge {
    val isNativeLoaded: Boolean by lazy {
        try {
            System.loadLibrary("archiver_yv")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
    }

    fun getEngineBanner(): String {
        return if (isNativeLoaded) {
            nativeEngineVersion()
        } else {
            "Archiver-YV Hybrid JVM/NIO Engine (${Runtime.getRuntime().availableProcessors()} cores)"
        }
    }

    external fun nativeEngineVersion(): String
    external fun nativeRequestCancel(cancel: Boolean)
    external fun nativeRequestPause(pause: Boolean)
    external fun nativeComputeCrc32(filePath: String): Long
    external fun nativeCompressGzip(
        sourcePath: String,
        destGzPath: String,
        level: Int,
        callback: NativeProgressCallback?
    ): Int

    external fun nativeDecompressGzip(
        gzPath: String,
        destPath: String,
        callback: NativeProgressCallback?
    ): Int
}
