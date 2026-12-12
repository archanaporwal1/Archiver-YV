package com.example

import android.app.Application
import com.example.data.apk.ApkManager
import com.example.data.archive.ArchiveEngine
import com.example.data.crypto.ChecksumEngine
import com.example.data.crypto.PasswordVaultRepository
import com.example.data.storage.FileRepository
import com.example.data.storage.PreferencesRepository
import com.example.data.storage.StorageAnalyzer
import com.example.service.ArchiveTaskQueueManager
import com.example.service.ArchiveWorkerService

class ArchiverContainer(app: Application) {
    val archiveEngine = ArchiveEngine()
    val checksumEngine = ChecksumEngine()
    val fileRepository = FileRepository(app)
    val preferencesRepository = PreferencesRepository(app)
    val passwordVaultRepository = PasswordVaultRepository(app)
    val storageAnalyzer = StorageAnalyzer(checksumEngine)
    val apkManager = ApkManager(app)
    val queueManager = ArchiveTaskQueueManager(app, archiveEngine, checksumEngine)
}

class ArchiverApplication : Application() {
    lateinit var container: ArchiverContainer
        private set

    override fun onCreate() {
        super.onCreate()
        ArchiveWorkerService.ensureChannel(this)
        container = ArchiverContainer(this)
    }
}
