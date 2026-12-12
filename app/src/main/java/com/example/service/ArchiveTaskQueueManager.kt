package com.example.service

import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.archive.ArchiveEngine
import com.example.data.crypto.ChecksumEngine
import com.example.domain.model.ArchiveTask
import com.example.domain.model.ArchiveTaskStatus
import com.example.domain.model.ArchiveTaskType
import com.example.domain.model.CompressionRequest
import com.example.domain.model.ExtractionRequest
import com.example.nativebridge.NativeArchiveBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File

class ArchiveTaskQueueManager(
    private val context: Context,
    private val archiveEngine: ArchiveEngine,
    private val checksumEngine: ChecksumEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _tasks = MutableStateFlow<List<ArchiveTask>>(emptyList())
    val tasks: StateFlow<List<ArchiveTask>> = _tasks.asStateFlow()

    private val cancelledIds = mutableSetOf<String>()
    private val pausedIds = mutableSetOf<String>()
    private val activeJobs = mutableMapOf<String, Job>()
    private var parallelMode: Boolean = true
    private var semaphore = Semaphore(2)

    fun setExecutionMode(parallel: Boolean) {
        parallelMode = parallel
        semaphore = Semaphore(if (parallel) 3 else 1)
    }

    fun enqueueCompress(request: CompressionRequest) {
        val outName = File(request.outputFilePath).name
        val task = ArchiveTask(
            title = "Compress → $outName",
            type = ArchiveTaskType.COMPRESS,
            threadCount = request.threadCount
        )
        enqueueInternal(task) { startTime ->
            val out = archiveEngine.compressFiles(
                request = request,
                onProgress = { processed, total, entry ->
                    updateProgress(task.id, processed, total, entry, startTime)
                },
                isCancelled = { cancelledIds.contains(task.id) },
                isPaused = { pausedIds.contains(task.id) }
            )
            "Created ${out.name} (${out.length() / 1024} KB)"
        }
    }

    fun enqueueExtract(request: ExtractionRequest) {
        val archiveName = File(request.archivePath).name
        val task = ArchiveTask(
            title = "Extract ← $archiveName",
            type = ArchiveTaskType.EXTRACT,
            threadCount = Runtime.getRuntime().availableProcessors().coerceIn(2, 8)
        )
        enqueueInternal(task) { startTime ->
            val dest = archiveEngine.extractArchive(
                request = request,
                onProgress = { processed, total, entry ->
                    updateProgress(task.id, processed, total, entry, startTime)
                },
                isCancelled = { cancelledIds.contains(task.id) },
                isPaused = { pausedIds.contains(task.id) }
            )
            "Extracted to ${dest.name}"
        }
    }

    fun enqueueIntegrityTest(archiveFile: File, password: String? = null) {
        val task = ArchiveTask(
            title = "Test Integrity • ${archiveFile.name}",
            type = ArchiveTaskType.TEST_INTEGRITY
        )
        enqueueInternal(task) { startTime ->
            archiveEngine.testArchiveIntegrity(archiveFile, password) { processed, total, entry ->
                updateProgress(task.id, processed, total, entry, startTime)
            }
        }
    }

    fun togglePause(taskId: String) {
        if (pausedIds.contains(taskId)) {
            pausedIds.remove(taskId)
            NativeArchiveBridge.nativeRequestPause(false)
            updateTask(taskId) { it.copy(status = ArchiveTaskStatus.RUNNING) }
        } else {
            pausedIds.add(taskId)
            NativeArchiveBridge.nativeRequestPause(true)
            updateTask(taskId) { it.copy(status = ArchiveTaskStatus.PAUSED) }
        }
    }

    fun cancelTask(taskId: String) {
        cancelledIds.add(taskId)
        NativeArchiveBridge.nativeRequestCancel(true)
        activeJobs[taskId]?.cancel()
        updateTask(taskId) { it.copy(status = ArchiveTaskStatus.CANCELLED) }
    }

    fun clearFinished() {
        _tasks.update { list ->
            list.filter {
                it.status == ArchiveTaskStatus.QUEUED ||
                    it.status == ArchiveTaskStatus.RUNNING ||
                    it.status == ArchiveTaskStatus.PAUSED
            }
        }
    }

    private fun enqueueInternal(
        task: ArchiveTask,
        block: suspend (startTimeMs: Long) -> String
    ) {
        _tasks.update { listOf(task) + it }
        startWorkerServiceIfNeeded()

        val job = scope.launch {
            semaphore.withPermit {
                if (cancelledIds.contains(task.id)) return@withPermit
                val startTime = System.currentTimeMillis()
                updateTask(task.id) { it.copy(status = ArchiveTaskStatus.RUNNING) }
                try {
                    val summary = block(startTime)
                    updateTask(task.id) {
                        it.copy(
                            status = ArchiveTaskStatus.COMPLETED,
                            progress = 1f,
                            resultSummary = summary,
                            etaSeconds = 0L
                        )
                    }
                } catch (_: InterruptedException) {
                    updateTask(task.id) { it.copy(status = ArchiveTaskStatus.CANCELLED) }
                } catch (t: Throwable) {
                    updateTask(task.id) {
                        it.copy(
                            status = ArchiveTaskStatus.FAILED,
                            errorMessage = t.message ?: "Operation failed"
                        )
                    }
                }
            }
        }
        activeJobs[task.id] = job
    }

    private fun updateProgress(
        taskId: String,
        processed: Long,
        total: Long,
        entry: String,
        startTimeMs: Long
    ) {
        val elapsedSec = ((System.currentTimeMillis() - startTimeMs) / 1000.0).coerceAtLeast(0.1)
        val speed = (processed / elapsedSec).toLong()
        val remaining = (total - processed).coerceAtLeast(0L)
        val eta = if (speed > 0L) remaining / speed else 0L
        val pct = if (total > 0L) (processed.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
        updateTask(taskId) {
            it.copy(
                progress = pct,
                processedBytes = processed,
                totalBytes = total,
                speedBytesPerSec = speed,
                etaSeconds = eta,
                currentFile = entry
            )
        }
    }

    private fun updateTask(taskId: String, transform: (ArchiveTask) -> ArchiveTask) {
        _tasks.update { list -> list.map { if (it.id == taskId) transform(it) else it } }
    }

    private fun startWorkerServiceIfNeeded() {
        runCatching {
            val intent = Intent(context, ArchiveWorkerService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
