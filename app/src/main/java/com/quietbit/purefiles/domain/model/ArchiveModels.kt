package com.quietbit.purefiles.domain.model

import java.util.Locale

enum class ArchiveFormat(val defaultExtension: String, val supportsCreation: Boolean) {
    ZIP("zip", true),
    SEVEN_Z("7z", true),
    TAR("tar", false),
    TAR_GZ("tar.gz", true),
    RAR("rar", false);

    companion object {
        fun fromFileName(fileName: String): ArchiveFormat? {
            val lower = fileName.lowercase(Locale.ROOT)
            return when {
                lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> TAR_GZ
                lower.endsWith(".zip") || lower.endsWith(".cbz") -> ZIP
                lower.endsWith(".7z") -> SEVEN_Z
                lower.endsWith(".tar") -> TAR
                lower.endsWith(".rar") || lower.endsWith(".cbr") -> RAR
                else -> null
            }
        }
    }
}

enum class CompressionLevel {
    FAST,
    NORMAL,
    ULTRA
}

data class ArchiveEntryItem(
    val entryPath: String,
    val name: String,
    val parentPath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val compressedSizeBytes: Long,
    val lastModified: Long,
    val isEncrypted: Boolean
)

data class ArchiveCreateRequest(
    val sourcePaths: List<String>,
    val destinationArchivePath: String,
    val format: ArchiveFormat,
    val compressionLevel: CompressionLevel = CompressionLevel.NORMAL,
    val password: String? = null
)

class ZipSlipException(val offendingEntry: String) :
    SecurityException("Unsafe archive entry blocked by Zip Slip protection: $offendingEntry")

class ArchivePasswordRequiredException(message: String = "Archive requires a password") :
    IllegalStateException(message)

class InvalidArchivePasswordException(message: String = "Invalid archive password") :
    IllegalArgumentException(message)
