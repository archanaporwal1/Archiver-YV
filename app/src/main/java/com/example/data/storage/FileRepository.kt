package com.example.data.storage

import android.content.Context
import android.os.Build
import android.os.Environment
import com.example.domain.model.FileNode
import com.example.domain.model.PreviewPayload
import com.example.domain.model.SortField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.CompressionLevel
import net.lingala.zip4j.model.enums.CompressionMethod
import java.io.File

class FileRepository(private val context: Context) {

    fun hasAllFilesPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    fun getPrimaryRootPath(): String {
        val ext = Environment.getExternalStorageDirectory()
        return if (ext != null && ext.exists() && ext.canRead()) {
            ext.absolutePath
        } else {
            getWorkspaceRoot().absolutePath
        }
    }

    fun getWorkspaceRoot(): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        val workspace = File(base, "ArchiverYV_Workspace")
        if (!workspace.exists()) workspace.mkdirs()
        return workspace
    }

    fun getQuickLocations(): List<Pair<String, String>> {
        val list = mutableListOf<Pair<String, String>>()
        list += "Workspace" to getWorkspaceRoot().absolutePath
        val ext = Environment.getExternalStorageDirectory()
        if (ext != null && ext.exists()) {
            list += "Internal Storage" to ext.absolutePath
            val downloads = File(ext, "Download")
            if (downloads.exists()) list += "Downloads" to downloads.absolutePath
            val documents = File(ext, "Documents")
            if (documents.exists()) list += "Documents" to documents.absolutePath
            val androidData = File(ext, "Android/data")
            if (androidData.exists()) list += "Android/data" to androidData.absolutePath
            val androidObb = File(ext, "Android/obb")
            if (androidObb.exists()) list += "Android/obb" to androidObb.absolutePath
        }
        return list
    }

    suspend fun ensureWorkspaceSeeded() = withContext(Dispatchers.IO) {
        val root = getWorkspaceRoot()
        val marker = File(root, ".yv_initialized")
        if (marker.exists()) return@withContext

        val projectsDir = File(root, "Sample_Projects").apply { mkdirs() }
        val configJson = File(projectsDir, "archiver_config.json").apply {
            writeText(
                """
                {
                  "app": "Archiver-YV",
                  "package": "in.archiver.yourview",
                  "engine": "Native C++17 + Hybrid JVM",
                  "features": ["AES-256", "7z LZMA2", "Smart Extract", "Dual-Pane"],
                  "telemetry": false,
                  "internetPermission": false
                }
                """.trimIndent()
            )
        }
        val scriptKt = File(projectsDir, "SampleProcessor.kt").apply {
            writeText(
                """
                package `in`.archiver.yourview.sample

                fun main() {
                    val formats = listOf("7z", "zip", "tar.xz", "tar.gz", "zst")
                    println("Ready to compress ${'$'}{formats.size} formats offline.")
                }
                """.trimIndent()
            )
        }
        val notesMd = File(root, "README_ArchiverYV.txt").apply {
            writeText(
                """
                Archiver-YV Offline Workspace
                =============================
                - Tap any icon to select a file/folder, or tap the name to open/inspect it.
                - Tap Sample_Bundle.zip to browse inside it without extracting, test integrity,
                  edit entries in-place, or run Smart Extract.
                - Use Dual-Pane mode from the top bar to copy/move across directories effortlessly.
                """.trimIndent()
            )
        }

        val sampleZip = File(root, "Sample_Bundle.zip")
        if (!sampleZip.exists()) {
            val zip = ZipFile(sampleZip)
            val params = ZipParameters().apply {
                compressionMethod = CompressionMethod.DEFLATE
                compressionLevel = CompressionLevel.NORMAL
            }
            zip.addFiles(listOf(configJson, scriptKt, notesMd), params)
        }
        marker.writeText("1")
    }

    suspend fun listDirectory(
        path: String,
        showHidden: Boolean,
        sortField: SortField,
        ascending: Boolean,
        searchQuery: String = ""
    ): List<FileNode> = withContext(Dispatchers.IO) {
        val dir = File(path)
        if (!dir.exists() || !dir.isDirectory) return@withContext emptyList()
        val children = dir.listFiles() ?: return@withContext emptyList()

        val regex = buildSearchRegex(searchQuery)

        val nodes = children.asSequence()
            .filter { showHidden || !it.name.startsWith(".") }
            .filter { regex == null || regex.containsMatchIn(it.name) }
            .map { file ->
                val isDir = file.isDirectory
                FileNode(
                    name = file.name,
                    path = file.absolutePath,
                    isDirectory = isDir,
                    sizeBytes = if (isDir) 0L else file.length(),
                    lastModified = file.lastModified(),
                    childCount = if (isDir) (file.listFiles()?.size ?: 0) else 0
                )
            }
            .toList()

        sortNodes(nodes, sortField, ascending)
    }

    fun sortNodes(
        nodes: List<FileNode>,
        sortField: SortField,
        ascending: Boolean
    ): List<FileNode> {
        val comparator = when (sortField) {
            SortField.NAME -> compareBy<FileNode> { !it.isDirectory }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            SortField.SIZE -> compareBy<FileNode> { !it.isDirectory }.thenBy { it.sizeBytes }
            SortField.DATE -> compareBy<FileNode> { !it.isDirectory }.thenBy { it.lastModified }
            SortField.TYPE -> compareBy<FileNode> { !it.isDirectory }.thenBy { !it.isArchive }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.extension }
            SortField.EXTENSION -> compareBy<FileNode> { !it.isDirectory }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.extension }
        }
        val sorted = nodes.sortedWith(comparator)
        return if (ascending) sorted else {
            val dirs = sorted.filter { it.isDirectory }.reversed()
            val files = sorted.filter { !it.isDirectory }.reversed()
            dirs + files
        }
    }

    suspend fun createFolder(parentPath: String, name: String): Boolean = withContext(Dispatchers.IO) {
        val target = File(parentPath, name.trim())
        if (target.exists()) false else target.mkdirs()
    }

    suspend fun renameFile(path: String, newName: String): Boolean = withContext(Dispatchers.IO) {
        val src = File(path)
        val dst = File(src.parentFile, newName.trim())
        if (!src.exists() || dst.exists()) false else src.renameTo(dst)
    }

    suspend fun deletePaths(paths: List<String>): Int = withContext(Dispatchers.IO) {
        var count = 0
        paths.forEach { p ->
            val f = File(p)
            if (f.exists() && f.deleteRecursively()) count++
        }
        count
    }

    suspend fun copyOrMovePaths(
        paths: List<String>,
        destinationDir: String,
        move: Boolean
    ): Int = withContext(Dispatchers.IO) {
        val destFolder = File(destinationDir)
        if (!destFolder.exists()) destFolder.mkdirs()
        val destCanonical = destFolder.canonicalPath
        var count = 0
        paths.forEach { srcPath ->
            val src = File(srcPath)
            if (src.exists()) {
                val srcCanonical = src.canonicalPath
                val isSelfOrDescendant = destCanonical == srcCanonical ||
                    destCanonical.startsWith(srcCanonical + File.separator)
                if (src.isDirectory && isSelfOrDescendant) {
                    return@forEach
                }
                val target = resolveNonColliding(destFolder, src.name)
                if (move && src.renameTo(target)) {
                    count++
                } else {
                    src.copyRecursively(target, overwrite = false)
                    if (move) src.deleteRecursively()
                    count++
                }
            }
        }
        count
    }

    suspend fun loadPreview(file: File): PreviewPayload = withContext(Dispatchers.IO) {
        val ext = file.extension.lowercase()
        val isImage = ext in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")
        val maxRead = 1024 * 1024
        val bytes = file.inputStream().use { input ->
            val buffer = ByteArray(minOf(file.length(), maxRead.toLong()).toInt().coerceAtLeast(0))
            val read = if (buffer.isNotEmpty()) input.read(buffer) else 0
            if (read > 0 && read < buffer.size) buffer.copyOf(read) else buffer
        }
        val isTextExt = ext in setOf("txt", "log", "json", "xml", "kt", "kts", "java", "py", "yaml", "yml", "md", "cpp", "h", "c", "sh", "properties", "toml", "csv")
        val looksBinary = !isTextExt && bytes.take(512).any { b -> b.toInt() == 0 }
        PreviewPayload(
            title = file.name,
            sourcePath = file.absolutePath,
            extension = ext,
            byteSize = file.length(),
            textContent = if (!isImage && !looksBinary) String(bytes, Charsets.UTF_8) else null,
            rawBytes = bytes,
            isBinary = looksBinary,
            isImage = isImage
        )
    }

    private fun resolveNonColliding(parent: File, name: String): File {
        var candidate = File(parent, name)
        if (!candidate.exists()) return candidate
        val base = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.', "")
        var idx = 1
        while (candidate.exists()) {
            val newName = if (ext.isNotEmpty() && name.contains('.')) "${base}_$idx.$ext" else "${name}_$idx"
            candidate = File(parent, newName)
            idx++
        }
        return candidate
    }

    private fun buildSearchRegex(query: String): Regex? {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return null
        return runCatching {
            if (trimmed.startsWith("re:", ignoreCase = true)) {
                Regex(trimmed.drop(3), RegexOption.IGNORE_CASE)
            } else if (trimmed.contains('*') || trimmed.contains('?')) {
                val pattern = trimmed
                    .replace(".", "\\.")
                    .replace("*", ".*")
                    .replace("?", ".")
                Regex("^$pattern$", RegexOption.IGNORE_CASE)
            } else {
                Regex(Regex.escape(trimmed), RegexOption.IGNORE_CASE)
            }
        }.getOrNull()
    }
}
