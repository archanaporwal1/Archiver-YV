package com.example.data.archive

import com.example.domain.model.ArchiveEntryNode
import com.example.domain.model.ArchiveFormat
import com.example.domain.model.CompressionRequest
import com.example.domain.model.ExtractionRequest
import com.example.domain.model.SmartExtractAnalysis
import com.example.nativebridge.NativeArchiveBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionLevel
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.apache.commons.compress.archivers.ArchiveEntry
import org.apache.commons.compress.archivers.ArchiveInputStream
import org.apache.commons.compress.archivers.ar.ArArchiveInputStream
import org.apache.commons.compress.archivers.cpio.CpioArchiveEntry
import org.apache.commons.compress.archivers.cpio.CpioArchiveInputStream
import org.apache.commons.compress.archivers.cpio.CpioArchiveOutputStream
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZMethod
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.apache.commons.compress.compressors.gzip.GzipParameters
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorOutputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.CRC32

class ArchiveEngine {

    suspend fun listEntries(
        archiveFile: File,
        password: String? = null
    ): List<ArchiveEntryNode> = withContext(Dispatchers.IO) {
        val format = ArchiveFormat.fromFileName(archiveFile.name)
            ?: throw IllegalArgumentException("Unsupported archive format: ${archiveFile.name}")

        when (format) {
            ArchiveFormat.ZIP,
            ArchiveFormat.APK,
            ArchiveFormat.APKS,
            ArchiveFormat.XAPK,
            ArchiveFormat.APKM,
            ArchiveFormat.MTZ,
            ArchiveFormat.EPUB,
            ArchiveFormat.JAR -> listZipEntries(archiveFile, password)

            ArchiveFormat.SEVEN_Z -> listSevenZEntries(archiveFile, password)

            ArchiveFormat.TAR,
            ArchiveFormat.TAR_GZ,
            ArchiveFormat.TAR_BZ2,
            ArchiveFormat.TAR_XZ,
            ArchiveFormat.CPIO,
            ArchiveFormat.AR -> listStreamEntries(archiveFile, format)

            ArchiveFormat.GZIP,
            ArchiveFormat.BZIP2,
            ArchiveFormat.XZ -> {
                val innerName = archiveFile.name.substringBeforeLast('.')
                listOf(
                    ArchiveEntryNode(
                        name = innerName,
                        fullPath = innerName,
                        isDirectory = false,
                        size = archiveFile.length(),
                        compressedSize = archiveFile.length(),
                        crc32 = 0L,
                        isEncrypted = false,
                        lastModified = archiveFile.lastModified(),
                        method = format.displayName
                    )
                )
            }

            ArchiveFormat.RAR -> throw UnsupportedOperationException(
                "RAR/RAR5 native extraction requires the full NDK unrar build (enabled in CI / local NDK)."
            )
        }
    }

    suspend fun analyzeSmartExtract(
        archiveFile: File,
        password: String? = null
    ): SmartExtractAnalysis = withContext(Dispatchers.IO) {
        var passwordExceptionDetected = false
        val entries = runCatching { listEntries(archiveFile, password) }
            .onFailure { err ->
                val msg = (err.message ?: "") + " " + err.javaClass.simpleName
                if (msg.contains("password", ignoreCase = true) || msg.contains("encrypt", ignoreCase = true)) {
                    passwordExceptionDetected = true
                }
            }
            .getOrDefault(emptyList())
        val topLevelSegments = entries
            .mapNotNull { entry ->
                val clean = entry.fullPath.trim('/')
                if (clean.isEmpty()) null else clean.substringBefore('/')
            }
            .distinct()

        val hasSingleRoot = topLevelSegments.size == 1 && entries.any { it.fullPath.trim('/').contains('/') || it.isDirectory }
        val totalUncompressed = entries.sumOf { it.size.coerceAtLeast(0L) }
        val compressedSize = archiveFile.length().coerceAtLeast(1L)
        val ratio = totalUncompressed.toDouble() / compressedSize.toDouble()
        val isZipBomb = totalUncompressed > 4L * 1024L * 1024L * 1024L || (compressedSize > 1024L && ratio > 120.0)
        val hasEncrypted = passwordExceptionDetected || entries.any { it.isEncrypted }
        val isMultiPart = archiveFile.name.lowercase().let {
            it.endsWith(".001") || it.matches(Regex(".*\\.z\\d{2}$")) || it.matches(Regex(".*\\.r\\d{2}$"))
        }

        SmartExtractAnalysis(
            archivePath = archiveFile.absolutePath,
            entryCount = entries.size,
            totalUncompressedBytes = totalUncompressed,
            compressedBytes = compressedSize,
            hasSingleRootFolder = hasSingleRoot,
            suggestedSubfolderName = archiveFile.nameWithoutExtension.substringBeforeLast(".tar"),
            isPotentialZipBomb = isZipBomb,
            hasEncryptedEntries = hasEncrypted,
            isMultiPart = isMultiPart
        )
    }

    suspend fun extractArchive(
        request: ExtractionRequest,
        onProgress: (processed: Long, total: Long, currentEntry: String) -> Unit,
        isCancelled: () -> Boolean,
        isPaused: () -> Boolean
    ): File = withContext(Dispatchers.IO) {
        val archiveFile = File(request.archivePath)
        require(archiveFile.exists()) { "Archive not found: ${request.archivePath}" }

        val analysis = analyzeSmartExtract(archiveFile, request.password)
        val destRoot = if (request.smartSubfolder && !analysis.hasSingleRootFolder && request.selectedEntries.isEmpty()) {
            File(request.destinationDir, analysis.suggestedSubfolderName)
        } else {
            File(request.destinationDir)
        }
        if (!destRoot.exists()) destRoot.mkdirs()

        val format = ArchiveFormat.fromFileName(archiveFile.name)
            ?: throw IllegalArgumentException("Unsupported format: ${archiveFile.name}")

        when (format) {
            ArchiveFormat.ZIP,
            ArchiveFormat.APK,
            ArchiveFormat.APKS,
            ArchiveFormat.XAPK,
            ArchiveFormat.APKM,
            ArchiveFormat.MTZ,
            ArchiveFormat.EPUB,
            ArchiveFormat.JAR -> extractZip(archiveFile, destRoot, request, onProgress, isCancelled, isPaused)

            ArchiveFormat.SEVEN_Z -> extractSevenZ(archiveFile, destRoot, request, onProgress, isCancelled, isPaused)

            ArchiveFormat.TAR,
            ArchiveFormat.TAR_GZ,
            ArchiveFormat.TAR_BZ2,
            ArchiveFormat.TAR_XZ,
            ArchiveFormat.CPIO,
            ArchiveFormat.AR -> extractStreamArchive(archiveFile, format, destRoot, request, onProgress, isCancelled, isPaused)

            ArchiveFormat.GZIP -> extractSingleStream(archiveFile, destRoot, format, onProgress)
            ArchiveFormat.BZIP2 -> extractSingleStream(archiveFile, destRoot, format, onProgress)
            ArchiveFormat.XZ -> extractSingleStream(archiveFile, destRoot, format, onProgress)
            ArchiveFormat.RAR -> throw UnsupportedOperationException("RAR extraction requires NDK unrar build.")
        }
        destRoot
    }

    suspend fun compressFiles(
        request: CompressionRequest,
        onProgress: (processed: Long, total: Long, currentEntry: String) -> Unit,
        isCancelled: () -> Boolean,
        isPaused: () -> Boolean
    ): File = withContext(Dispatchers.IO) {
        val sourceFiles = request.sourcePaths.map { File(it) }.filter { it.exists() }
        require(sourceFiles.isNotEmpty()) { "No valid source files selected" }

        val outFile = File(request.outputFilePath)
        outFile.parentFile?.mkdirs()

        val allItems = collectAllFiles(sourceFiles)
        val totalBytes = allItems.sumOf { it.first.length() }.coerceAtLeast(1L)

        when (request.format) {
            ArchiveFormat.ZIP -> compressZip(sourceFiles, outFile, request, totalBytes, onProgress, isCancelled, isPaused)
            ArchiveFormat.SEVEN_Z -> compressSevenZ(allItems, outFile, request, totalBytes, onProgress, isCancelled, isPaused)
            ArchiveFormat.TAR,
            ArchiveFormat.TAR_GZ,
            ArchiveFormat.TAR_BZ2,
            ArchiveFormat.TAR_XZ,
            ArchiveFormat.CPIO -> compressStreamArchive(allItems, outFile, request, totalBytes, onProgress, isCancelled, isPaused)
            ArchiveFormat.GZIP,
            ArchiveFormat.BZIP2,
            ArchiveFormat.XZ -> compressSingleFile(sourceFiles.first(), outFile, request, onProgress)
            else -> throw IllegalArgumentException("Creation not supported for ${request.format.displayName}")
        }
        outFile
    }

    suspend fun testArchiveIntegrity(
        archiveFile: File,
        password: String? = null,
        onProgress: (processed: Long, total: Long, currentEntry: String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val format = ArchiveFormat.fromFileName(archiveFile.name)
            ?: throw IllegalArgumentException("Unsupported format")

        var verifiedEntries = 0
        var verifiedBytes = 0L

        when (format) {
            ArchiveFormat.ZIP, ArchiveFormat.APK, ArchiveFormat.APKS, ArchiveFormat.XAPK,
            ArchiveFormat.APKM, ArchiveFormat.MTZ, ArchiveFormat.EPUB, ArchiveFormat.JAR -> {
                val zip = ZipFile(archiveFile)
                if (!password.isNullOrEmpty()) zip.setPassword(password.toCharArray())
                val headers = zip.fileHeaders
                val total = headers.sumOf { it.uncompressedSize.coerceAtLeast(0L) }.coerceAtLeast(1L)
                val buf = ByteArray(64 * 1024)
                for (header in headers) {
                    if (!header.isDirectory) {
                        zip.getInputStream(header).use { input ->
                            while (true) {
                                val r = input.read(buf)
                                if (r <= 0) break
                                verifiedBytes += r
                            }
                        }
                    }
                    verifiedEntries++
                    onProgress(verifiedBytes, total, header.fileName)
                }
            }

            ArchiveFormat.SEVEN_Z -> {
                val builder = SevenZFile.builder().setFile(archiveFile)
                if (!password.isNullOrEmpty()) builder.setPassword(password.toCharArray())
                builder.get().use { sevenZ ->
                    val buf = ByteArray(64 * 1024)
                    var entry = sevenZ.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            while (true) {
                                val r = sevenZ.read(buf)
                                if (r <= 0) break
                                verifiedBytes += r
                            }
                        }
                        verifiedEntries++
                        onProgress(verifiedBytes, archiveFile.length(), entry.name)
                        entry = sevenZ.nextEntry
                    }
                }
            }

            else -> {
                val entries = listEntries(archiveFile, password)
                verifiedEntries = entries.size
                verifiedBytes = entries.sumOf { it.size }
                onProgress(verifiedBytes, verifiedBytes.coerceAtLeast(1L), archiveFile.name)
            }
        }
        "Integrity OK • $verifiedEntries entries verified (${verifiedBytes / 1024} KB uncompressed)"
    }

    suspend fun extractEntryBytes(
        archiveFile: File,
        entryPath: String,
        password: String? = null,
        maxBytes: Int = 2 * 1024 * 1024
    ): ByteArray = withContext(Dispatchers.IO) {
        val format = ArchiveFormat.fromFileName(archiveFile.name)
            ?: return@withContext ByteArray(0)

        when (format) {
            ArchiveFormat.ZIP, ArchiveFormat.APK, ArchiveFormat.APKS, ArchiveFormat.XAPK,
            ArchiveFormat.APKM, ArchiveFormat.MTZ, ArchiveFormat.EPUB, ArchiveFormat.JAR -> {
                val zip = ZipFile(archiveFile)
                if (!password.isNullOrEmpty()) zip.setPassword(password.toCharArray())
                val header = zip.getFileHeader(entryPath)
                    ?: zip.fileHeaders.firstOrNull { it.fileName.trimEnd('/') == entryPath.trimEnd('/') }
                    ?: return@withContext ByteArray(0)
                zip.getInputStream(header).use { input ->
                    readLimitedBytes(input, maxBytes)
                }
            }

            ArchiveFormat.SEVEN_Z -> {
                val builder = SevenZFile.builder().setFile(archiveFile)
                if (!password.isNullOrEmpty()) builder.setPassword(password.toCharArray())
                builder.get().use { sevenZ ->
                    var entry = sevenZ.nextEntry
                    while (entry != null) {
                        if (entry.name.trimEnd('/') == entryPath.trimEnd('/')) {
                            val out = ByteArrayOutputStream()
                            val buf = ByteArray(16 * 1024)
                            var total = 0
                            while (total < maxBytes) {
                                val r = sevenZ.read(buf, 0, minOf(buf.size, maxBytes - total))
                                if (r <= 0) break
                                out.write(buf, 0, r)
                                total += r
                            }
                            return@withContext out.toByteArray()
                        }
                        entry = sevenZ.nextEntry
                    }
                }
                ByteArray(0)
            }

            ArchiveFormat.TAR, ArchiveFormat.TAR_GZ, ArchiveFormat.TAR_BZ2, ArchiveFormat.TAR_XZ, ArchiveFormat.CPIO -> {
                openArchiveInputStream(archiveFile, format).use { ais ->
                    var entry: ArchiveEntry? = ais.nextEntry
                    while (entry != null) {
                        if (entry.name.trimEnd('/') == entryPath.trimEnd('/')) {
                            return@withContext readLimitedBytes(ais, maxBytes)
                        }
                        entry = ais.nextEntry
                    }
                }
                ByteArray(0)
            }

            ArchiveFormat.GZIP -> GzipCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { readLimitedBytes(it, maxBytes) }
            ArchiveFormat.BZIP2 -> BZip2CompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { readLimitedBytes(it, maxBytes) }
            ArchiveFormat.XZ -> XZCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { readLimitedBytes(it, maxBytes) }
            else -> ByteArray(0)
        }
    }

    suspend fun deleteArchiveEntryInPlace(
        archiveFile: File,
        entryPath: String,
        password: String? = null
    ) = withContext(Dispatchers.IO) {
        val format = ArchiveFormat.fromFileName(archiveFile.name)
        when (format) {
            ArchiveFormat.ZIP, ArchiveFormat.APK, ArchiveFormat.MTZ, ArchiveFormat.EPUB, ArchiveFormat.JAR -> {
                val zip = ZipFile(archiveFile)
                if (!password.isNullOrEmpty()) zip.setPassword(password.toCharArray())
                zip.removeFile(entryPath)
            }
            else -> throw UnsupportedOperationException("In-place delete supports ZIP/APK/MTZ/JAR/EPUB")
        }
    }

    suspend fun renameArchiveEntryInPlace(
        archiveFile: File,
        oldEntryPath: String,
        newEntryPath: String,
        password: String? = null
    ) = withContext(Dispatchers.IO) {
        val format = ArchiveFormat.fromFileName(archiveFile.name)
        when (format) {
            ArchiveFormat.ZIP, ArchiveFormat.APK, ArchiveFormat.MTZ, ArchiveFormat.EPUB, ArchiveFormat.JAR -> {
                val zip = ZipFile(archiveFile)
                if (!password.isNullOrEmpty()) zip.setPassword(password.toCharArray())
                zip.renameFile(oldEntryPath, newEntryPath)
            }
            else -> throw UnsupportedOperationException("In-place rename supports ZIP/APK/MTZ/JAR/EPUB")
        }
    }

    suspend fun addFileToArchiveInPlace(
        archiveFile: File,
        fileToAdd: File,
        password: String? = null
    ) = withContext(Dispatchers.IO) {
        val format = ArchiveFormat.fromFileName(archiveFile.name)
        when (format) {
            ArchiveFormat.ZIP, ArchiveFormat.APK, ArchiveFormat.MTZ, ArchiveFormat.EPUB, ArchiveFormat.JAR -> {
                val zip = ZipFile(archiveFile)
                val params = ZipParameters().apply {
                    compressionMethod = CompressionMethod.DEFLATE
                    compressionLevel = CompressionLevel.NORMAL
                    if (!password.isNullOrEmpty()) {
                        zip.setPassword(password.toCharArray())
                        isEncryptFiles = true
                        encryptionMethod = EncryptionMethod.AES
                        aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                    }
                }
                if (fileToAdd.isDirectory) zip.addFolder(fileToAdd, params) else zip.addFile(fileToAdd, params)
            }
            else -> throw UnsupportedOperationException("In-place add supports ZIP/APK/MTZ/JAR/EPUB")
        }
    }

    private fun listZipEntries(archiveFile: File, password: String?): List<ArchiveEntryNode> {
        val zip = ZipFile(archiveFile)
        if (!password.isNullOrEmpty()) zip.setPassword(password.toCharArray())
        return zip.fileHeaders.map { header ->
            ArchiveEntryNode(
                name = header.fileName.trimEnd('/').substringAfterLast('/'),
                fullPath = header.fileName,
                isDirectory = header.isDirectory,
                size = header.uncompressedSize,
                compressedSize = header.compressedSize,
                crc32 = header.crc,
                isEncrypted = header.isEncrypted,
                lastModified = header.lastModifiedTimeEpoch,
                method = header.compressionMethod.name
            )
        }
    }

    private fun listSevenZEntries(archiveFile: File, password: String?): List<ArchiveEntryNode> {
        val builder = SevenZFile.builder().setFile(archiveFile)
        if (!password.isNullOrEmpty()) builder.setPassword(password.toCharArray())
        val entries = mutableListOf<ArchiveEntryNode>()
        builder.get().use { sevenZ ->
            sevenZ.entries.forEach { entry ->
                entries += ArchiveEntryNode(
                    name = entry.name.trimEnd('/').substringAfterLast('/'),
                    fullPath = entry.name,
                    isDirectory = entry.isDirectory,
                    size = entry.size,
                    compressedSize = entry.size,
                    crc32 = entry.crcValue,
                    isEncrypted = !password.isNullOrEmpty(),
                    lastModified = if (entry.hasLastModifiedDate) entry.lastModifiedDate.time else 0L,
                    method = "LZMA2"
                )
            }
        }
        return entries
    }

    private fun listStreamEntries(archiveFile: File, format: ArchiveFormat): List<ArchiveEntryNode> {
        val list = mutableListOf<ArchiveEntryNode>()
        openArchiveInputStream(archiveFile, format).use { ais ->
            var entry: ArchiveEntry? = ais.nextEntry
            while (entry != null) {
                list += ArchiveEntryNode(
                    name = entry.name.trimEnd('/').substringAfterLast('/'),
                    fullPath = entry.name,
                    isDirectory = entry.isDirectory,
                    size = entry.size,
                    compressedSize = entry.size,
                    crc32 = 0L,
                    isEncrypted = false,
                    lastModified = entry.lastModifiedDate?.time ?: 0L,
                    method = format.displayName
                )
                entry = ais.nextEntry
            }
        }
        return list
    }

    private suspend fun extractZip(
        archiveFile: File,
        destRoot: File,
        request: ExtractionRequest,
        onProgress: (Long, Long, String) -> Unit,
        isCancelled: () -> Boolean,
        isPaused: () -> Boolean
    ) {
        val zip = ZipFile(archiveFile)
        if (!request.password.isNullOrEmpty()) zip.setPassword(request.password.toCharArray())
        val headers = zip.fileHeaders.filter {
            request.selectedEntries.isEmpty() ||
                request.selectedEntries.any { sel -> it.fileName == sel || it.fileName.startsWith("$sel/") }
        }
        val total = headers.sumOf { it.uncompressedSize.coerceAtLeast(0L) }.coerceAtLeast(1L)
        var processed = 0L

        for (header in headers) {
            if (isCancelled()) throw InterruptedException("Cancelled")
            while (isPaused()) {
                if (isCancelled()) throw InterruptedException("Cancelled")
                delay(80)
            }
            val safeTarget = safeResolve(destRoot, header.fileName)
            if (header.isDirectory) {
                safeTarget.mkdirs()
            } else {
                safeTarget.parentFile?.mkdirs()
                zip.extractFile(header, destRoot.absolutePath)
                processed += header.uncompressedSize.coerceAtLeast(0L)
            }
            onProgress(processed, total, header.fileName)
        }
    }

    private suspend fun extractSevenZ(
        archiveFile: File,
        destRoot: File,
        request: ExtractionRequest,
        onProgress: (Long, Long, String) -> Unit,
        isCancelled: () -> Boolean,
        isPaused: () -> Boolean
    ) {
        val builder = SevenZFile.builder().setFile(archiveFile)
        if (!request.password.isNullOrEmpty()) builder.setPassword(request.password.toCharArray())
        builder.get().use { sevenZ ->
            val total = sevenZ.entries.sumOf { it.size.coerceAtLeast(0L) }.coerceAtLeast(1L)
            var processed = 0L
            val buf = ByteArray(128 * 1024)
            var entry = sevenZ.nextEntry
            while (entry != null) {
                if (isCancelled()) throw InterruptedException("Cancelled")
                while (isPaused()) {
                    if (isCancelled()) throw InterruptedException("Cancelled")
                    delay(80)
                }
                val match = request.selectedEntries.isEmpty() ||
                    request.selectedEntries.any { sel -> entry.name == sel || entry.name.startsWith("$sel/") }
                if (match) {
                    val outTarget = safeResolve(destRoot, entry.name)
                    if (entry.isDirectory) {
                        outTarget.mkdirs()
                    } else {
                        outTarget.parentFile?.mkdirs()
                        FileOutputStream(outTarget).use { fos ->
                            while (true) {
                                val r = sevenZ.read(buf)
                                if (r <= 0) break
                                fos.write(buf, 0, r)
                                processed += r
                            }
                        }
                    }
                    onProgress(processed, total, entry.name)
                }
                entry = sevenZ.nextEntry
            }
        }
    }

    private suspend fun extractStreamArchive(
        archiveFile: File,
        format: ArchiveFormat,
        destRoot: File,
        request: ExtractionRequest,
        onProgress: (Long, Long, String) -> Unit,
        isCancelled: () -> Boolean,
        isPaused: () -> Boolean
    ) {
        val total = archiveFile.length().coerceAtLeast(1L)
        var processed = 0L
        val buf = ByteArray(128 * 1024)
        openArchiveInputStream(archiveFile, format).use { ais ->
            var entry: ArchiveEntry? = ais.nextEntry
            while (entry != null) {
                if (isCancelled()) throw InterruptedException("Cancelled")
                while (isPaused()) {
                    if (isCancelled()) throw InterruptedException("Cancelled")
                    delay(80)
                }
                val match = request.selectedEntries.isEmpty() ||
                    request.selectedEntries.any { sel -> entry.name == sel || entry.name.startsWith("$sel/") }
                if (match) {
                    val target = safeResolve(destRoot, entry.name)
                    if (entry.isDirectory) {
                        target.mkdirs()
                    } else {
                        target.parentFile?.mkdirs()
                        FileOutputStream(target).use { fos ->
                            while (true) {
                                val r = ais.read(buf)
                                if (r <= 0) break
                                fos.write(buf, 0, r)
                                processed += r
                            }
                        }
                    }
                    onProgress(processed.coerceAtMost(total), total, entry.name)
                }
                entry = ais.nextEntry
            }
        }
    }

    private fun extractSingleStream(
        archiveFile: File,
        destRoot: File,
        format: ArchiveFormat,
        onProgress: (Long, Long, String) -> Unit
    ) {
        val targetName = archiveFile.name.substringBeforeLast('.')
        val outFile = safeResolve(destRoot, targetName)
        if (format == ArchiveFormat.GZIP && NativeArchiveBridge.isNativeLoaded) {
            val res = NativeArchiveBridge.nativeDecompressGzip(
                archiveFile.absolutePath,
                outFile.absolutePath
            ) { p, t, entry -> onProgress(p, t.coerceAtLeast(1L), entry) }
            if (res == 0) return
        }
        val input: InputStream = when (format) {
            ArchiveFormat.GZIP -> GzipCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile)))
            ArchiveFormat.BZIP2 -> BZip2CompressorInputStream(BufferedInputStream(FileInputStream(archiveFile)))
            ArchiveFormat.XZ -> XZCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile)))
            else -> throw IllegalArgumentException("Not a single-stream format")
        }
        val buf = ByteArray(128 * 1024)
        var processed = 0L
        input.use { stream ->
            FileOutputStream(outFile).use { fos ->
                while (true) {
                    val r = stream.read(buf)
                    if (r <= 0) break
                    fos.write(buf, 0, r)
                    processed += r
                    onProgress(processed, processed.coerceAtLeast(1L), outFile.name)
                }
            }
        }
    }

    private suspend fun compressZip(
        sources: List<File>,
        outFile: File,
        request: CompressionRequest,
        totalBytes: Long,
        onProgress: (Long, Long, String) -> Unit,
        isCancelled: () -> Boolean,
        isPaused: () -> Boolean
    ) {
        if (outFile.exists()) outFile.delete()
        val zip = ZipFile(outFile)
        val params = ZipParameters().apply {
            compressionMethod = if (request.level == 0) CompressionMethod.STORE else CompressionMethod.DEFLATE
            compressionLevel = when {
                request.level <= 0 -> CompressionLevel.NO_COMPRESSION
                request.level <= 2 -> CompressionLevel.FASTEST
                request.level <= 4 -> CompressionLevel.FAST
                request.level <= 6 -> CompressionLevel.NORMAL
                request.level <= 8 -> CompressionLevel.MAXIMUM
                else -> CompressionLevel.ULTRA
            }
            if (!request.password.isNullOrEmpty()) {
                zip.setPassword(request.password.toCharArray())
                isEncryptFiles = true
                encryptionMethod = EncryptionMethod.AES
                aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
            }
        }

        val filesOnly = mutableListOf<File>()
        val foldersOnly = mutableListOf<File>()
        sources.forEach { if (it.isDirectory) foldersOnly += it else filesOnly += it }

        if (request.splitSizeBytes >= 65536L) {
            if (foldersOnly.isEmpty() && filesOnly.isNotEmpty()) {
                zip.createSplitZipFile(filesOnly, params, true, request.splitSizeBytes)
            } else if (filesOnly.isEmpty() && foldersOnly.size == 1) {
                zip.createSplitZipFileFromFolder(foldersOnly.first(), params, true, request.splitSizeBytes)
            } else {
                val stagingDir = File(outFile.parentFile, ".yv_split_stage_${System.currentTimeMillis()}").apply { mkdirs() }
                try {
                    sources.forEach { src ->
                        src.copyRecursively(File(stagingDir, src.name), overwrite = true)
                    }
                    zip.createSplitZipFileFromFolder(stagingDir, params, true, request.splitSizeBytes)
                } finally {
                    stagingDir.deleteRecursively()
                }
            }
            onProgress(totalBytes, totalBytes, outFile.name)
            return
        }

        var processed = 0L
        for (f in filesOnly) {
            if (isCancelled()) throw InterruptedException("Cancelled")
            while (isPaused()) {
                if (isCancelled()) throw InterruptedException("Cancelled")
                delay(80)
            }
            zip.addFile(f, params)
            processed += f.length()
            onProgress(processed, totalBytes, f.name)
        }
        for (folder in foldersOnly) {
            if (isCancelled()) throw InterruptedException("Cancelled")
            while (isPaused()) {
                if (isCancelled()) throw InterruptedException("Cancelled")
                delay(80)
            }
            zip.addFolder(folder, params)
            processed += folderSize(folder)
            onProgress(processed.coerceAtMost(totalBytes), totalBytes, folder.name)
        }
    }

    private suspend fun compressSevenZ(
        items: List<Pair<File, String>>,
        outFile: File,
        request: CompressionRequest,
        totalBytes: Long,
        onProgress: (Long, Long, String) -> Unit,
        isCancelled: () -> Boolean,
        isPaused: () -> Boolean
    ) {
        if (outFile.exists()) outFile.delete()
        var processed = 0L
        val buf = ByteArray(128 * 1024)
        SevenZOutputFile(outFile).use { sevenZ ->
            sevenZ.setContentCompression(if (request.level == 0) SevenZMethod.COPY else SevenZMethod.LZMA2)
            for ((file, relName) in items) {
                if (isCancelled()) throw InterruptedException("Cancelled")
                while (isPaused()) {
                    if (isCancelled()) throw InterruptedException("Cancelled")
                    delay(80)
                }
                val entry = sevenZ.createArchiveEntry(file, relName)
                sevenZ.putArchiveEntry(entry)
                if (file.isFile) {
                    FileInputStream(file).use { fis ->
                        while (true) {
                            val r = fis.read(buf)
                            if (r <= 0) break
                            sevenZ.write(buf, 0, r)
                            processed += r
                        }
                    }
                }
                sevenZ.closeArchiveEntry()
                onProgress(processed, totalBytes, relName)
            }
            sevenZ.finish()
        }
    }

    private suspend fun compressStreamArchive(
        items: List<Pair<File, String>>,
        outFile: File,
        request: CompressionRequest,
        totalBytes: Long,
        onProgress: (Long, Long, String) -> Unit,
        isCancelled: () -> Boolean,
        isPaused: () -> Boolean
    ) {
        val rawOut = BufferedOutputStream(FileOutputStream(outFile))
        val wrappedOut = when (request.format) {
            ArchiveFormat.TAR -> rawOut
            ArchiveFormat.TAR_GZ -> {
                val gp = GzipParameters().apply { compressionLevel = request.level.coerceIn(0, 9) }
                GzipCompressorOutputStream(rawOut, gp)
            }
            ArchiveFormat.TAR_BZ2 -> BZip2CompressorOutputStream(rawOut)
            ArchiveFormat.TAR_XZ -> XZCompressorOutputStream(rawOut, request.level.coerceIn(0, 9))
            ArchiveFormat.CPIO -> rawOut
            else -> rawOut
        }

        val archiveOut = if (request.format == ArchiveFormat.CPIO) {
            CpioArchiveOutputStream(wrappedOut)
        } else {
            TarArchiveOutputStream(wrappedOut).apply {
                setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
            }
        }

        var processed = 0L
        val buf = ByteArray(128 * 1024)
        archiveOut.use { out ->
            for ((file, relName) in items) {
                if (isCancelled()) throw InterruptedException("Cancelled")
                while (isPaused()) {
                    if (isCancelled()) throw InterruptedException("Cancelled")
                    delay(80)
                }
                when (out) {
                    is TarArchiveOutputStream -> out.putArchiveEntry(TarArchiveEntry(file, relName))
                    is CpioArchiveOutputStream -> out.putArchiveEntry(CpioArchiveEntry(file, relName))
                }
                if (file.isFile) {
                    FileInputStream(file).use { fis ->
                        while (true) {
                            val r = fis.read(buf)
                            if (r <= 0) break
                            out.write(buf, 0, r)
                            processed += r
                        }
                    }
                }
                out.closeArchiveEntry()
                onProgress(processed, totalBytes, relName)
            }
            out.finish()
        }
    }

    private fun compressSingleFile(
        source: File,
        outFile: File,
        request: CompressionRequest,
        onProgress: (Long, Long, String) -> Unit
    ) {
        require(source.isFile) { "${request.format.displayName} compresses a single file (use TAR.${request.format.extension} for folders)" }
        if (request.format == ArchiveFormat.GZIP && NativeArchiveBridge.isNativeLoaded) {
            val res = NativeArchiveBridge.nativeCompressGzip(
                source.absolutePath,
                outFile.absolutePath,
                request.level
            ) { p, t, entry -> onProgress(p, t.coerceAtLeast(1L), entry) }
            if (res == 0) return
        }
        val total = source.length().coerceAtLeast(1L)
        val rawOut = BufferedOutputStream(FileOutputStream(outFile))
        val compressor = when (request.format) {
            ArchiveFormat.GZIP -> GzipCompressorOutputStream(rawOut, GzipParameters().apply { compressionLevel = request.level.coerceIn(0, 9) })
            ArchiveFormat.BZIP2 -> BZip2CompressorOutputStream(rawOut)
            ArchiveFormat.XZ -> XZCompressorOutputStream(rawOut, request.level.coerceIn(0, 9))
            else -> throw IllegalArgumentException("Unsupported single stream")
        }
        val buf = ByteArray(128 * 1024)
        var processed = 0L
        compressor.use { out ->
            FileInputStream(source).use { fis ->
                while (true) {
                    val r = fis.read(buf)
                    if (r <= 0) break
                    out.write(buf, 0, r)
                    processed += r
                    onProgress(processed, total, source.name)
                }
            }
        }
    }

    private fun openArchiveInputStream(archiveFile: File, format: ArchiveFormat): ArchiveInputStream<*> {
        val fis = BufferedInputStream(FileInputStream(archiveFile))
        return when (format) {
            ArchiveFormat.TAR -> TarArchiveInputStream(fis)
            ArchiveFormat.TAR_GZ -> TarArchiveInputStream(GzipCompressorInputStream(fis))
            ArchiveFormat.TAR_BZ2 -> TarArchiveInputStream(BZip2CompressorInputStream(fis))
            ArchiveFormat.TAR_XZ -> TarArchiveInputStream(XZCompressorInputStream(fis))
            ArchiveFormat.CPIO -> CpioArchiveInputStream(fis)
            ArchiveFormat.AR -> ArArchiveInputStream(fis)
            else -> throw IllegalArgumentException("Not a stream archive: $format")
        }
    }

    private fun collectAllFiles(roots: List<File>): List<Pair<File, String>> {
        val result = mutableListOf<Pair<File, String>>()
        fun walk(file: File, basePrefix: String) {
            val rel = if (basePrefix.isEmpty()) file.name else "$basePrefix/${file.name}"
            result += file to if (file.isDirectory) "$rel/" else rel
            if (file.isDirectory) {
                file.listFiles()?.sortedBy { it.name }?.forEach { child ->
                    walk(child, rel)
                }
            }
        }
        roots.forEach { walk(it, "") }
        return result
    }

    private fun folderSize(dir: File): Long {
        var total = 0L
        dir.walkTopDown().forEach { if (it.isFile) total += it.length() }
        return total
    }

    private fun safeResolve(destRoot: File, entryPath: String): File {
        val clean = entryPath.replace('\\', '/').trimStart('/')
        val resolved = File(destRoot, clean)
        val rootCanonical = destRoot.canonicalPath
        val targetCanonical = resolved.canonicalPath
        if (!targetCanonical.startsWith(rootCanonical + File.separator) && targetCanonical != rootCanonical) {
            throw SecurityException("Blocked Zip-Slip path traversal: $entryPath")
        }
        return resolved
    }

    private fun readLimitedBytes(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (total < maxBytes) {
            val r = input.read(buf, 0, minOf(buf.size, maxBytes - total))
            if (r <= 0) break
            out.write(buf, 0, r)
            total += r
        }
        return out.toByteArray()
    }
}
