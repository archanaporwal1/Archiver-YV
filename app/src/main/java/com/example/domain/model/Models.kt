package com.example.domain.model

import java.util.UUID

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light")
}

enum class AppThemeAccent(val label: String) {
    EMERALD("Emerald"),
    COBALT("Cobalt"),
    AMBER("Amber"),
    CRIMSON("Crimson")
}

enum class DensityMode(val label: String) {
    COMPACT("Compact"),
    COMFORTABLE("Comfortable")
}

enum class SortField(val label: String) {
    NAME("Name"),
    SIZE("Size"),
    DATE("Date"),
    TYPE("Type"),
    EXTENSION("Extension")
}

enum class ArchiveFormat(
    val id: String,
    val extension: String,
    val displayName: String,
    val supportsCreation: Boolean,
    val supportsEncryption: Boolean,
    val supportsSplitting: Boolean,
    val supportsInPlaceEdit: Boolean
) {
    ZIP("zip", "zip", "ZIP", true, true, true, true),
    SEVEN_Z("7z", "7z", "7-Zip (LZMA2)", true, false, false, true),
    TAR("tar", "tar", "TAR", true, false, false, true),
    TAR_GZ("tgz", "tar.gz", "TAR.GZ", true, false, false, false),
    TAR_BZ2("tbz2", "tar.bz2", "TAR.BZ2", true, false, false, false),
    TAR_XZ("txz", "tar.xz", "TAR.XZ", true, false, false, false),
    GZIP("gz", "gz", "GZIP", true, false, false, false),
    BZIP2("bz2", "bz2", "BZIP2", true, false, false, false),
    XZ("xz", "xz", "XZ", true, false, false, false),
    CPIO("cpio", "cpio", "CPIO", true, false, false, false),
    APK("apk", "apk", "APK / Bundle", false, false, false, true),
    APKS("apks", "apks", "Split APKS", false, false, false, false),
    XAPK("xapk", "xapk", "XAPK", false, false, false, false),
    APKM("apkm", "apkm", "APKM", false, false, false, false),
    MTZ("mtz", "mtz", "MIUI Theme (MTZ)", false, false, false, true),
    EPUB("epub", "epub", "EPUB", false, false, false, true),
    JAR("jar", "jar", "JAR / WAR", false, false, false, true),
    AR("deb", "deb", "DEB / AR", false, false, false, false),
    RAR("rar", "rar", "RAR / RAR5", false, false, false, false);

    companion object {
        val creatableFormats: List<ArchiveFormat> = entries.filter { it.supportsCreation }

        fun fromFileName(name: String): ArchiveFormat? {
            val lower = name.lowercase()
            return when {
                lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> TAR_GZ
                lower.endsWith(".tar.bz2") || lower.endsWith(".tbz2") -> TAR_BZ2
                lower.endsWith(".tar.xz") || lower.endsWith(".txz") -> TAR_XZ
                lower.endsWith(".zip") || lower.matches(Regex(".*\\.z\\d{2}$")) || lower.endsWith(".zip.001") -> ZIP
                lower.endsWith(".7z") || lower.endsWith(".7z.001") -> SEVEN_Z
                lower.endsWith(".tar") -> TAR
                lower.endsWith(".gz") -> GZIP
                lower.endsWith(".bz2") -> BZIP2
                lower.endsWith(".xz") -> XZ
                lower.endsWith(".cpio") -> CPIO
                lower.endsWith(".apk") -> APK
                lower.endsWith(".apks") -> APKS
                lower.endsWith(".xapk") -> XAPK
                lower.endsWith(".apkm") -> APKM
                lower.endsWith(".mtz") -> MTZ
                lower.endsWith(".epub") -> EPUB
                lower.endsWith(".jar") || lower.endsWith(".war") -> JAR
                lower.endsWith(".deb") || lower.endsWith(".ar") -> AR
                lower.endsWith(".rar") || lower.matches(Regex(".*\\.r\\d{2}$")) -> RAR
                else -> null
            }
        }
    }
}

enum class SplitPreset(val label: String, val bytes: Long) {
    NONE("No Split (Single File)", 0L),
    EMAIL_25MB("Email (25 MB)", 25L * 1024L * 1024L),
    WHATSAPP_100MB("WhatsApp (100 MB)", 100L * 1024L * 1024L),
    TELEGRAM_2GB("Telegram (2 GB)", 2000L * 1024L * 1024L),
    FAT32_4GB("FAT32 Limit (4 GB)", 4000L * 1024L * 1024L),
    SMALL_1MB("Test Split (1 MB)", 1024L * 1024L)
}

data class FileNode(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val extension: String = name.substringAfterLast('.', "").lowercase(),
    val isArchive: Boolean = !isDirectory && ArchiveFormat.fromFileName(name) != null,
    val isHidden: Boolean = name.startsWith("."),
    val childCount: Int = 0,
    val isVirtualEntry: Boolean = false,
    val archiveContainerPath: String? = null,
    val archiveEntryPath: String? = null
)

data class ArchiveEntryNode(
    val name: String,
    val fullPath: String,
    val isDirectory: Boolean,
    val size: Long,
    val compressedSize: Long,
    val crc32: Long,
    val isEncrypted: Boolean,
    val lastModified: Long,
    val method: String = "Deflate"
)

data class SmartExtractAnalysis(
    val archivePath: String,
    val entryCount: Int,
    val totalUncompressedBytes: Long,
    val compressedBytes: Long,
    val hasSingleRootFolder: Boolean,
    val suggestedSubfolderName: String,
    val isPotentialZipBomb: Boolean,
    val hasEncryptedEntries: Boolean,
    val isMultiPart: Boolean
)

data class CompressionRequest(
    val sourcePaths: List<String>,
    val outputFilePath: String,
    val format: ArchiveFormat,
    val level: Int = 6,
    val password: String? = null,
    val splitSizeBytes: Long = 0L,
    val threadCount: Int = Runtime.getRuntime().availableProcessors().coerceIn(1, 8)
)

data class ExtractionRequest(
    val archivePath: String,
    val destinationDir: String,
    val password: String? = null,
    val smartSubfolder: Boolean = true,
    val selectedEntries: Set<String> = emptySet()
)

enum class ArchiveTaskType {
    COMPRESS,
    EXTRACT,
    TEST_INTEGRITY,
    CHECKSUM,
    DUPLICATE_SCAN
}

enum class ArchiveTaskStatus {
    QUEUED,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class ArchiveTask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val type: ArchiveTaskType,
    val status: ArchiveTaskStatus = ArchiveTaskStatus.QUEUED,
    val progress: Float = 0f,
    val processedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long = 0L,
    val currentFile: String = "",
    val threadCount: Int = 4,
    val resultSummary: String? = null,
    val errorMessage: String? = null
)

data class ChecksumReport(
    val fileName: String,
    val filePath: String,
    val fileSize: Long,
    val crc32: String,
    val md5: String,
    val sha1: String,
    val sha256: String,
    val sha512: String,
    val usedNativeCrc: Boolean
)

data class VaultPasswordEntry(
    val id: String,
    val label: String,
    val encryptedPayloadBase64: String,
    val ivBase64: String,
    val createdAt: Long,
    val decryptedPreview: String? = null
)

data class ApkInspectionResult(
    val filePath: String,
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val targetSdk: Int,
    val permissions: List<String>,
    val splitEntries: List<String>,
    val signatureSha256: String,
    val isBundle: Boolean
)

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val sourceApkPath: String,
    val splitApkPaths: List<String>,
    val sizeBytes: Long
)

data class FolderSizeItem(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val fileCount: Int,
    val fraction: Float
)

data class DuplicateGroup(
    val sha256: String,
    val sizeEachBytes: Long,
    val files: List<FileNode>
)

data class StorageAnalysisResult(
    val rootPath: String,
    val totalDeviceBytes: Long,
    val freeDeviceBytes: Long,
    val scannedBytes: Long,
    val folderBreakdown: List<FolderSizeItem>,
    val largeArchives: List<FileNode>,
    val duplicateGroups: List<DuplicateGroup>
)

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val currentPath: String,
    val activeArchivePath: String? = null,
    val internalArchiveDir: String = "",
    val activeArchivePassword: String? = null
)

data class ClipboardState(
    val paths: List<String> = emptyList(),
    val isCut: Boolean = false
)

data class PreviewPayload(
    val title: String,
    val sourcePath: String,
    val extension: String,
    val byteSize: Long,
    val textContent: String? = null,
    val rawBytes: ByteArray = ByteArray(0),
    val isBinary: Boolean = false,
    val isImage: Boolean = false
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PreviewPayload) return false
        return title == other.title && sourcePath == other.sourcePath && byteSize == other.byteSize
    }

    override fun hashCode(): Int {
        return title.hashCode() * 31 + sourcePath.hashCode()
    }
}
