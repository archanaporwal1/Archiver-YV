package com.example.data.crypto

import com.example.domain.model.ChecksumReport
import com.example.nativebridge.NativeArchiveBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.zip.CRC32

class ChecksumEngine {
    suspend fun computeAll(file: File): ChecksumReport = withContext(Dispatchers.IO) {
        require(file.exists() && file.isFile) { "File not found: ${file.absolutePath}" }

        var usedNative = false
        val nativeCrc = if (NativeArchiveBridge.isNativeLoaded) {
            val res = NativeArchiveBridge.nativeComputeCrc32(file.absolutePath)
            if (res >= 0L) {
                usedNative = true
                res
            } else -1L
        } else -1L

        val crc32 = CRC32()
        val md5 = MessageDigest.getInstance("MD5")
        val sha1 = MessageDigest.getInstance("SHA-1")
        val sha256 = MessageDigest.getInstance("SHA-256")
        val sha512 = MessageDigest.getInstance("SHA-512")

        val buffer = ByteArray(256 * 1024)
        FileInputStream(file).use { fis ->
            while (true) {
                val read = fis.read(buffer)
                if (read <= 0) break
                if (!usedNative) crc32.update(buffer, 0, read)
                md5.update(buffer, 0, read)
                sha1.update(buffer, 0, read)
                sha256.update(buffer, 0, read)
                sha512.update(buffer, 0, read)
            }
        }

        val crcValue = if (usedNative) nativeCrc else crc32.value
        ChecksumReport(
            fileName = file.name,
            filePath = file.absolutePath,
            fileSize = file.length(),
            crc32 = "%08X".format(crcValue and 0xFFFFFFFFL),
            md5 = md5.digest().toHex(),
            sha1 = sha1.digest().toHex(),
            sha256 = sha256.digest().toHex(),
            sha512 = sha512.digest().toHex(),
            usedNativeCrc = usedNative
        )
    }

    fun computeSha256Quick(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        FileInputStream(file).use { fis ->
            while (true) {
                val read = fis.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().toHex()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
