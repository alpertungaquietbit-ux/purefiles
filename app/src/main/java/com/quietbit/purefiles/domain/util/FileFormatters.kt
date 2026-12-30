package com.quietbit.purefiles.domain.util

import com.quietbit.purefiles.domain.model.ArchiveFormat
import com.quietbit.purefiles.domain.model.FileCategory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FileFormatters {

    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "svg")
    private val videoExtensions = setOf("mp4", "mkv", "avi", "mov", "webm", "3gp", "flv", "m4v")
    private val audioExtensions = setOf("mp3", "wav", "flac", "aac", "ogg", "m4a", "opus")
    private val documentExtensions = setOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
        "txt", "md", "csv", "json", "xml", "rtf", "odt", "ods", "epub"
    )

    fun formatFileSize(bytes: Long): String {
        if (bytes < 0L) return "0 B"
        if (bytes < 1024L) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unitIndex = -1
        while (value >= 1024.0 && unitIndex < units.lastIndex) {
            value /= 1024.0
            unitIndex++
        }
        return String.format(Locale.US, "%.1f %s", value, units[unitIndex])
    }

    fun formatDateTime(epochMillis: Long, locale: Locale = Locale.US): String {
        if (epochMillis <= 0L) return "-"
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm", locale)
        return formatter.format(Date(epochMillis))
    }

    fun extractExtension(fileName: String): String {
        val lower = fileName.lowercase(Locale.ROOT)
        if (lower.endsWith(".tar.gz")) return "tar.gz"
        val dotIndex = fileName.lastIndexOf('.')
        if (dotIndex <= 0 || dotIndex == fileName.lastIndex) return ""
        return fileName.substring(dotIndex + 1).lowercase(Locale.ROOT)
    }

    fun categorizeFileName(fileName: String): FileCategory? {
        if (ArchiveFormat.fromFileName(fileName) != null) return FileCategory.ARCHIVES
        return when (val ext = extractExtension(fileName)) {
            in imageExtensions -> FileCategory.IMAGES
            in videoExtensions -> FileCategory.VIDEOS
            in audioExtensions -> FileCategory.AUDIO
            in documentExtensions -> FileCategory.DOCUMENTS
            "apk", "apks", "xapk" -> FileCategory.APKS
            else -> if (ext.isEmpty()) null else null
        }
    }

    fun detectMimeType(fileName: String): String {
        if (ArchiveFormat.fromFileName(fileName) != null) {
            return when (ArchiveFormat.fromFileName(fileName)) {
                ArchiveFormat.ZIP -> "application/zip"
                ArchiveFormat.SEVEN_Z -> "application/x-7z-compressed"
                ArchiveFormat.RAR -> "application/vnd.rar"
                ArchiveFormat.TAR -> "application/x-tar"
                ArchiveFormat.TAR_GZ -> "application/gzip"
                null -> "application/octet-stream"
            }
        }
        return when (val ext = extractExtension(fileName)) {
            "pdf" -> "application/pdf"
            "txt", "md", "csv" -> "text/plain"
            "json" -> "application/json"
            "xml" -> "application/xml"
            "html", "htm" -> "text/html"
            "apk" -> "application/vnd.android.package-archive"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "svg" -> "image/svg+xml"
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "flac" -> "audio/flac"
            "ogg", "opus" -> "audio/ogg"
            "m4a", "aac" -> "audio/mp4"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xls" -> "application/vnd.ms-excel"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "ppt" -> "application/vnd.ms-powerpoint"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            else -> if (ext in imageExtensions) "image/*" else "application/octet-stream"
        }
    }
}
