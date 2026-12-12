package com.example.data.apk

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import com.example.domain.model.ApkInspectionResult
import com.example.domain.model.InstalledAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.CompressionLevel
import net.lingala.zip4j.model.enums.CompressionMethod
import java.io.File
import java.security.MessageDigest

class ApkManager(private val context: Context) {

    suspend fun inspectPackageFile(file: File): ApkInspectionResult = withContext(Dispatchers.IO) {
        val lower = file.name.lowercase()
        val isBundle = lower.endsWith(".apks") || lower.endsWith(".xapk") || lower.endsWith(".apkm")

        if (isBundle) {
            val zip = ZipFile(file)
            val apkEntries = zip.fileHeaders
                .filter { it.fileName.lowercase().endsWith(".apk") }
                .map { it.fileName }
            val tempDir = File(context.cacheDir, "apk_inspect_${System.currentTimeMillis()}").apply { mkdirs() }
            try {
                val baseEntry = zip.fileHeaders.firstOrNull {
                    it.fileName.equals("base.apk", ignoreCase = true) ||
                        it.fileName.lowercase().endsWith("/base.apk")
                } ?: zip.fileHeaders.firstOrNull { it.fileName.lowercase().endsWith(".apk") }

                if (baseEntry != null) {
                    zip.extractFile(baseEntry, tempDir.absolutePath)
                    val extractedBase = File(tempDir, baseEntry.fileName)
                    if (extractedBase.exists()) {
                        return@withContext inspectSingleApk(extractedBase, file.absolutePath, apkEntries, true)
                    }
                }
                ApkInspectionResult(
                    filePath = file.absolutePath,
                    packageName = file.nameWithoutExtension,
                    appName = file.nameWithoutExtension,
                    versionName = "Bundle",
                    versionCode = 0L,
                    minSdk = 21,
                    targetSdk = 35,
                    permissions = emptyList(),
                    splitEntries = apkEntries,
                    signatureSha256 = "Multi-APK Bundle (${apkEntries.size} splits)",
                    isBundle = true
                )
            } finally {
                tempDir.deleteRecursively()
            }
        } else {
            inspectSingleApk(file, file.absolutePath, emptyList(), false)
        }
    }

    private fun inspectSingleApk(
        apkFile: File,
        originalPath: String,
        splitEntries: List<String>,
        isBundle: Boolean
    ): ApkInspectionResult {
        val pm = context.packageManager
        val flags = PackageManager.GET_PERMISSIONS or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else 0

        @Suppress("DEPRECATION")
        val info = pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
        val appInfo = info?.applicationInfo?.apply {
            sourceDir = apkFile.absolutePath
            publicSourceDir = apkFile.absolutePath
        }
        val appName = appInfo?.let { pm.getApplicationLabel(it).toString() } ?: apkFile.nameWithoutExtension
        val perms = info?.requestedPermissions?.toList().orEmpty()
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info?.longVersionCode ?: 0L
        } else {
            @Suppress("DEPRECATION")
            info?.versionCode?.toLong() ?: 0L
        }

        val sigHash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val sigs = info?.signingInfo?.apkContentsSigners
            sigs?.firstOrNull()?.toByteArray()?.let { bytes ->
                MessageDigest.getInstance("SHA-256").digest(bytes)
                    .joinToString(":") { "%02X".format(it) }
            } ?: "Unsigned / v2+ check on install"
        } else {
            "Verified on install"
        }

        return ApkInspectionResult(
            filePath = originalPath,
            packageName = info?.packageName ?: "unknown.package",
            appName = appName,
            versionName = info?.versionName ?: "1.0",
            versionCode = versionCode,
            minSdk = appInfo?.minSdkVersion ?: 24,
            targetSdk = appInfo?.targetSdkVersion ?: 35,
            permissions = perms,
            splitEntries = splitEntries,
            signatureSha256 = sigHash,
            isBundle = isBundle
        )
    }

    suspend fun listInstalledUserApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }

        val seenPackages = mutableSetOf<String>()
        resolved.mapNotNull { resolveInfo ->
            val pkgName = resolveInfo.activityInfo?.packageName ?: return@mapNotNull null
            if (!seenPackages.add(pkgName)) return@mapNotNull null

            val pkg = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkgName, PackageManager.PackageInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkgName, 0)
                }
            }.getOrNull() ?: return@mapNotNull null

            val appInfo = pkg.applicationInfo ?: return@mapNotNull null
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            if (isSystem) return@mapNotNull null

            val baseApk = File(appInfo.sourceDir)
            val splits = appInfo.splitSourceDirs?.toList().orEmpty()
            val totalSize = baseApk.length() + splits.sumOf { File(it).length() }
            InstalledAppInfo(
                packageName = pkg.packageName,
                appName = pm.getApplicationLabel(appInfo).toString(),
                versionName = pkg.versionName ?: "1.0",
                sourceApkPath = appInfo.sourceDir,
                splitApkPaths = splits,
                sizeBytes = totalSize
            )
        }.sortedBy { it.appName.lowercase() }
    }

    suspend fun backupApp(app: InstalledAppInfo, destDir: File): File = withContext(Dispatchers.IO) {
        if (!destDir.exists()) destDir.mkdirs()
        val safeName = app.appName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        if (app.splitApkPaths.isEmpty()) {
            val out = File(destDir, "${safeName}_v${app.versionName}.apk")
            File(app.sourceApkPath).copyTo(out, overwrite = true)
            out
        } else {
            val out = File(destDir, "${safeName}_v${app.versionName}.apks")
            if (out.exists()) out.delete()
            val zip = ZipFile(out)
            val params = ZipParameters().apply {
                compressionMethod = CompressionMethod.STORE
                compressionLevel = CompressionLevel.NO_COMPRESSION
            }
            val files = listOf(File(app.sourceApkPath)) + app.splitApkPaths.map { File(it) }
            zip.addFiles(files.filter { it.exists() }, params)
            out
        }
    }

    suspend fun installPackageSession(file: File): Unit = withContext(Dispatchers.IO) {
        val lower = file.name.lowercase()
        val installDir = File(context.cacheDir, "apk_view_cache").apply { mkdirs() }
        val targetApk: File = if (lower.endsWith(".apks") || lower.endsWith(".xapk") || lower.endsWith(".apkm")) {
            val zip = ZipFile(file)
            val baseHeader = zip.fileHeaders.firstOrNull {
                it.fileName.equals("base.apk", ignoreCase = true) ||
                    it.fileName.lowercase().endsWith("/base.apk")
            } ?: zip.fileHeaders.firstOrNull { it.fileName.lowercase().endsWith(".apk") }
                ?: throw IllegalArgumentException("No APK payload found inside ${file.name}")

            zip.extractFile(baseHeader, installDir.absolutePath)
            File(installDir, baseHeader.fileName).also {
                require(it.exists()) { "Could not prepare APK from ${file.name}" }
            }
        } else {
            val staged = File(installDir, file.name)
            file.copyTo(staged, overwrite = true)
            staged
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            targetApk
        )
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(viewIntent)
    }
}
