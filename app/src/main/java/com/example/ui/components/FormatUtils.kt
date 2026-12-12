package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.example.domain.model.FileNode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}

fun formatTimestamp(ms: Long): String {
    if (ms <= 0L) return "—"
    return SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()).format(Date(ms))
}

fun iconForFileNode(node: FileNode): Pair<ImageVector, Color> {
    if (node.isDirectory) return Icons.Rounded.Folder to Color(0xFFD8B254)
    val ext = node.extension
    return when {
        ext in setOf("apk", "apks", "xapk", "apkm") -> Icons.Rounded.Android to Color(0xFF3DDC84)
        node.isArchive -> Icons.Rounded.FolderZip to Color(0xFF12E59B)
        ext in setOf("kt", "kts", "java", "py", "json", "xml", "yaml", "yml", "cpp", "c", "h", "sh") ->
            Icons.Rounded.Code to Color(0xFF4BA6FF)
        ext in setOf("png", "jpg", "jpeg", "webp", "gif", "svg") ->
            Icons.Rounded.Image to Color(0xFFFF7EB6)
        ext in setOf("mp3", "wav", "ogg", "flac", "m4a") ->
            Icons.Rounded.AudioFile to Color(0xFFFFB538)
        ext in setOf("mp4", "mkv", "webm", "mov") ->
            Icons.Rounded.VideoFile to Color(0xFFA78BFA)
        ext == "pdf" -> Icons.Rounded.PictureAsPdf to Color(0xFFFF5A79)
        ext in setOf("txt", "log", "md", "csv") -> Icons.Rounded.Description to Color(0xFF94A3B8)
        else -> Icons.AutoMirrored.Rounded.InsertDriveFile to Color(0xFF7D8B99)
    }
}

fun highlightCodeLine(line: String, extension: String): AnnotatedString {
    val keywordColor = Color(0xFF58A6FF)
    val stringColor = Color(0xFFA5D6FF)
    val commentColor = Color(0xFF6E7681)
    val numberColor = Color(0xFFFFB538)
    val tagColor = Color(0xFF12E59B)

    return buildAnnotatedString {
        append(line)
        val trimmed = line.trimStart()
        if (trimmed.startsWith("//") || trimmed.startsWith("#") || trimmed.startsWith("<!--")) {
            addStyle(SpanStyle(color = commentColor), 0, line.length)
            return@buildAnnotatedString
        }

        // Strings
        Regex("\"[^\"]*\"").findAll(line).forEach { match ->
            addStyle(SpanStyle(color = stringColor), match.range.first, match.range.last + 1)
        }

        // Numbers
        Regex("\\b\\d+(\\.\\d+)?\\b").findAll(line).forEach { match ->
            addStyle(SpanStyle(color = numberColor), match.range.first, match.range.last + 1)
        }

        // Language keywords / tags
        val keywords = when (extension.lowercase()) {
            "kt", "kts", "java" -> listOf("package", "import", "fun", "val", "var", "class", "object", "if", "else", "when", "return", "for", "while", "suspend", "private", "public")
            "py" -> listOf("def", "class", "import", "from", "return", "if", "elif", "else", "for", "while", "with", "as", "True", "False", "None")
            "json" -> emptyList()
            else -> listOf("true", "false", "null", "error", "warn", "info")
        }
        keywords.forEach { kw ->
            Regex("\\b$kw\\b").findAll(line).forEach { match ->
                addStyle(
                    SpanStyle(color = keywordColor, fontWeight = FontWeight.SemiBold),
                    match.range.first,
                    match.range.last + 1
                )
            }
        }
        if (extension.lowercase() == "xml") {
            Regex("</?[A-Za-z0-9_.:-]+").findAll(line).forEach { match ->
                addStyle(SpanStyle(color = tagColor, fontWeight = FontWeight.SemiBold), match.range.first, match.range.last + 1)
            }
        }
    }
}

fun formatHexDump(bytes: ByteArray, maxBytes: Int = 16 * 1024): List<String> {
    val limit = minOf(bytes.size, maxBytes)
    val lines = mutableListOf<String>()
    var offset = 0
    while (offset < limit) {
        val end = minOf(offset + 16, limit)
        val hexPart = StringBuilder()
        val asciiPart = StringBuilder()
        for (i in offset until offset + 16) {
            if (i < end) {
                val b = bytes[i].toInt() and 0xFF
                hexPart.append(String.format(Locale.US, "%02X ", b))
                asciiPart.append(if (b in 32..126) b.toChar() else '.')
            } else {
                hexPart.append("   ")
            }
            if (i == offset + 7) hexPart.append(' ')
        }
        lines += String.format(Locale.US, "%08X  %s |%s|", offset, hexPart.toString(), asciiPart.toString())
        offset += 16
    }
    if (bytes.size > limit) {
        lines += "... (${bytes.size - limit} more bytes truncated in quick hex view)"
    }
    return lines
}
