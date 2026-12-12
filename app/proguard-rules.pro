# Archiver-YV ProGuard / R8 Optimization Rules
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep JNI Bridge & Native Callbacks
-keep class com.example.nativebridge.NativeArchiveBridge { *; }
-keepclassmembers class com.example.nativebridge.NativeArchiveBridge {
    *;
}
-keepclassmembers class * {
    @androidx.annotation.Keep <methods>;
}

# Keep Apache Commons Compress, XZ, and Zip4j reflection classes
-keep class org.apache.commons.compress.** { *; }
-dontwarn org.apache.commons.compress.**
-keep class org.tukaani.xz.** { *; }
-dontwarn org.tukaani.xz.**
-keep class net.lingala.zip4j.** { *; }
-dontwarn net.lingala.zip4j.**

# Keep BroadcastReceiver & ForegroundService
-keep class com.example.service.ArchiveWorkerService { *; }
-keep class com.example.data.apk.PackageInstallReceiver { *; }
