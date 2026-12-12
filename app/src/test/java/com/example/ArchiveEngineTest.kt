package com.example

import com.example.data.archive.ArchiveEngine
import com.example.data.crypto.ChecksumEngine
import com.example.domain.model.ArchiveFormat
import com.example.domain.model.CompressionRequest
import com.example.domain.model.ExtractionRequest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ArchiveEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `compress list verify and smart extract zip with aes256`() = runTest {
        val engine = ArchiveEngine()
        val sample = tempFolder.newFile("notes.txt").apply {
            writeText("Archiver-YV Offline Test Payload")
        }
        val zipOut = File(tempFolder.root, "secure.zip")

        engine.compressFiles(
            request = CompressionRequest(
                sourcePaths = listOf(sample.absolutePath),
                outputFilePath = zipOut.absolutePath,
                format = ArchiveFormat.ZIP,
                level = 6,
                password = "TestSecretPassword123"
            ),
            onProgress = { _, _, _ -> },
            isCancelled = { false },
            isPaused = { false }
        )

        assertTrue(zipOut.exists())
        val entries = engine.listEntries(zipOut, "TestSecretPassword123")
        assertEquals(1, entries.size)
        assertEquals("notes.txt", entries.first().name)
        assertTrue(entries.first().isEncrypted)

        val analysis = engine.analyzeSmartExtract(zipOut, "TestSecretPassword123")
        assertTrue(!analysis.hasSingleRootFolder)
        assertEquals("secure", analysis.suggestedSubfolderName)

        val destDir = tempFolder.newFolder("extracted")
        val resolvedDest = engine.extractArchive(
            request = ExtractionRequest(
                archivePath = zipOut.absolutePath,
                destinationDir = destDir.absolutePath,
                password = "TestSecretPassword123",
                smartSubfolder = true
            ),
            onProgress = { _, _, _ -> },
            isCancelled = { false },
            isPaused = { false }
        )
        val extractedFile = File(resolvedDest, "notes.txt")
        assertTrue(extractedFile.exists())
        assertEquals("Archiver-YV Offline Test Payload", extractedFile.readText())
    }

    @Test
    fun `checksum engine computes deterministic crc32 and sha256`() = runTest {
        val checksum = ChecksumEngine()
        val file = tempFolder.newFile("hash_test.bin").apply {
            writeText("hello-archiver-yv")
        }
        val report = checksum.computeAll(file)
        assertEquals(8, report.crc32.length)
        assertEquals(64, report.sha256.length)
        assertEquals(128, report.sha512.length)
    }
}
