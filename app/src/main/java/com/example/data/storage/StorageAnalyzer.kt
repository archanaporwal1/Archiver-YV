package com.example.data.storage

import android.os.StatFs
import com.example.data.crypto.ChecksumEngine
import com.example.domain.model.ArchiveFormat
import com.example.domain.model.DuplicateGroup
import com.example.domain.model.FileNode
import com.example.domain.model.FolderSizeItem
import com.example.domain.model.StorageAnalysisResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class StorageAnalyzer(private val checksumEngine: ChecksumEngine) {

    suspend fun analyze(rootPath: String): StorageAnalysisResult = withContext(Dispatchers.IO) {
        val root = File(rootPath)
        val stat = runCatching { StatFs(root.absolutePath) }.getOrNull()
        val totalDevice = stat?.totalBytes ?: 0L
        val freeDevice = stat?.availableBytes ?: 0L

        val childFolders = mutableListOf<FolderSizeItem>()
        val archives = mutableListOf<FileNode>()
        val sizeBuckets = mutableMapOf<Long, MutableList<File>>()
        var scannedTotal = 0L

        val topChildren = root.listFiles()?.toList().orEmpty()
        var rootLooseSize = 0L
        var rootLooseCount = 0

        topChildren.forEach { child ->
            if (child.isDirectory) {
                var dirBytes = 0L
                var dirFiles = 0
                child.walkTopDown().maxDepth(5).forEach { f ->
                    if (f.isFile) {
                        val len = f.length()
                        dirBytes += len
                        dirFiles++
                        scannedTotal += len
                        if (ArchiveFormat.fromFileName(f.name) != null) {
                            archives += FileNode(
                                name = f.name,
                                path = f.absolutePath,
                                isDirectory = false,
                                sizeBytes = len,
                                lastModified = f.lastModified()
                            )
                        }
                        if (len in 1024L..(100L * 1024L * 1024L)) {
                            sizeBuckets.getOrPut(len) { mutableListOf() }.add(f)
                        }
                    }
                }
                childFolders += FolderSizeItem(
                    name = child.name,
                    path = child.absolutePath,
                    sizeBytes = dirBytes,
                    fileCount = dirFiles,
                    fraction = 0f
                )
            } else if (child.isFile) {
                val len = child.length()
                rootLooseSize += len
                rootLooseCount++
                scannedTotal += len
                if (ArchiveFormat.fromFileName(child.name) != null) {
                    archives += FileNode(
                        name = child.name,
                        path = child.absolutePath,
                        isDirectory = false,
                        sizeBytes = len,
                        lastModified = child.lastModified()
                    )
                }
                if (len in 1024L..(100L * 1024L * 1024L)) {
                    sizeBuckets.getOrPut(len) { mutableListOf() }.add(child)
                }
            }
        }

        if (rootLooseCount > 0) {
            childFolders += FolderSizeItem(
                name = "(Root Files)",
                path = root.absolutePath,
                sizeBytes = rootLooseSize,
                fileCount = rootLooseCount,
                fraction = 0f
            )
        }

        val denom = scannedTotal.coerceAtLeast(1L).toFloat()
        val sortedFolders = childFolders
            .sortedByDescending { it.sizeBytes }
            .take(10)
            .map { it.copy(fraction = (it.sizeBytes.toFloat() / denom).coerceIn(0f, 1f)) }

        val duplicates = mutableListOf<DuplicateGroup>()
        sizeBuckets.filterValues { it.size >= 2 }.forEach { (size, candidates) ->
            val byHash = candidates.groupBy { runCatching { checksumEngine.computeSha256Quick(it) }.getOrNull() }
            byHash.forEach { (hash, matches) ->
                if (hash != null && matches.size >= 2) {
                    duplicates += DuplicateGroup(
                        sha256 = hash,
                        sizeEachBytes = size,
                        files = matches.map { f ->
                            FileNode(
                                name = f.name,
                                path = f.absolutePath,
                                isDirectory = false,
                                sizeBytes = f.length(),
                                lastModified = f.lastModified()
                            )
                        }
                    )
                }
            }
        }

        StorageAnalysisResult(
            rootPath = root.absolutePath,
            totalDeviceBytes = totalDevice,
            freeDeviceBytes = freeDevice,
            scannedBytes = scannedTotal,
            folderBreakdown = sortedFolders,
            largeArchives = archives.sortedByDescending { it.sizeBytes }.take(15),
            duplicateGroups = duplicates.sortedByDescending { it.sizeEachBytes * it.files.size }
        )
    }
}
