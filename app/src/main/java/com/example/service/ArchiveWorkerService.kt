package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.ArchiverApplication
import com.example.R
import com.example.domain.model.ArchiveTaskStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class ArchiveWorkerService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var observerJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
        startForeground(NOTIFICATION_ID, buildNotification("Preparing archive queue...", 0, true))

        val queue = (application as? ArchiverApplication)?.container?.queueManager ?: return
        observerJob = serviceScope.launch {
            queue.tasks.collectLatest { tasks ->
                val active = tasks.firstOrNull {
                    it.status == ArchiveTaskStatus.RUNNING || it.status == ArchiveTaskStatus.PAUSED
                }
                if (active == null) {
                    val hasQueued = tasks.any { it.status == ArchiveTaskStatus.QUEUED }
                    if (!hasQueued) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                } else {
                    val speedMb = String.format(java.util.Locale.US, "%.1f MB/s", active.speedBytesPerSec / (1024f * 1024f))
                    val pct = (active.progress * 100).toInt()
                    val text = "${active.title} • $pct% ($speedMb, ETA ${active.etaSeconds}s)"
                    val manager = getSystemService(NotificationManager::class.java)
                    manager.notify(NOTIFICATION_ID, buildNotification(text, pct, false))
                }
            }
        }
    }

    override fun onDestroy() {
        observerJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun buildNotification(text: String, progress: Int, indeterminate: Boolean): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Archiver-YV Worker")
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(100, progress, indeterminate)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "archiver_yv_worker_channel"
        private const val NOTIFICATION_ID = 4041

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(NotificationManager::class.java)
                if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "Archive Operations",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Live progress, speed, and ETA for archive compression and extraction"
                    }
                    manager.createNotificationChannel(channel)
                }
            }
        }
    }
}
