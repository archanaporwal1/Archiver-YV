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

    @Test
    fun `tar gz roundtrip preserves files and directories`() = runTest {
        val engine = ArchiveEngine()
        val folder = tempFolder.newFolder("payload_dir")
        File(folder, "alpha.txt").writeText("alpha-data")
        val sub = File(folder, "nested").apply { mkdirs() }
        File(sub, "beta.json").writeText("{\"ok\":true}")

        val tgz = File(tempFolder.root, "bundle.tar.gz")
        engine.compressFiles(
            request = CompressionRequest(
                sourcePaths = listOf(folder.absolutePath),
                outputFilePath = tgz.absolutePath,
                format = ArchiveFormat.TAR_GZ,
                level = 5
            ),
            onProgress = { _, _, _ -> },
            isCancelled = { false },
            isPaused = { false }
        )
        assertTrue(tgz.exists())

        val analysis = engine.analyzeSmartExtract(tgz)
        assertTrue(analysis.hasSingleRootFolder)

        val outDir = tempFolder.newFolder("tgz_out")
        engine.extractArchive(
            request = ExtractionRequest(
                archivePath = tgz.absolutePath,
                destinationDir = outDir.absolutePath,
                smartSubfolder = true
            ),
            onProgress = { _, _, _ -> },
            isCancelled = { false },
            isPaused = { false }
        )
        assertEquals("alpha-data", File(outDir, "payload_dir/alpha.txt").readText())
        assertEquals("{\"ok\":true}", File(outDir, "payload_dir/nested/beta.json").readText())
    }

    @Test
    fun `zip slip entry is blocked during extraction`() = runTest {
        val engine = ArchiveEngine()
        val maliciousZip = File(tempFolder.root, "slip.zip")
        java.util.zip.ZipOutputStream(maliciousZip.outputStream()).use { zos ->
            zos.putNextEntry(java.util.zip.ZipEntry("../../escaped.txt"))
            zos.write("bad".toByteArray())
            zos.closeEntry()
        }

        val outDir = tempFolder.newFolder("safe_dest")
        var blocked = false
        try {
            engine.extractArchive(
                request = ExtractionRequest(
                    archivePath = maliciousZip.absolutePath,
                    destinationDir = outDir.absolutePath,
                    smartSubfolder = false
                ),
                onProgress = { _, _, _ -> },
                isCancelled = { false },
                isPaused = { false }
            )
        } catch (_: SecurityException) {
            blocked = true
        }
        assertTrue("Zip-Slip traversal should throw SecurityException", blocked)
    }
}

