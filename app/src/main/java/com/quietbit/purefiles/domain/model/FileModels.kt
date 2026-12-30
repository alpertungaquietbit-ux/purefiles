package com.quietbit.purefiles.domain.model

enum class FileCategory {
    DOWNLOADS,
    IMAGES,
    VIDEOS,
    AUDIO,
    DOCUMENTS,
    APKS,
    ARCHIVES,
    FAVORITES,
    RECENT
}

enum class FileSortField {
    NAME,
    DATE,
    SIZE,
    TYPE
}

enum class SortOrder {
    ASCENDING,
    DESCENDING
}

enum class ViewMode {
    LIST,
    GRID
}

enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    OLED
}

enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    TR("tr"),
    EN("en");

    companion object {
        fun fromTag(tag: String): AppLanguage =
            entries.firstOrNull { it.tag.equals(tag, ignoreCase = true) } ?: SYSTEM
    }
}

data class FileItem(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val extension: String,
    val mimeType: String,
    val isHidden: Boolean,
    val childCount: Int = 0
) {
    val isArchive: Boolean
        get() = !isDirectory && ArchiveFormat.fromFileName(name) != null
}

data class StorageSummary(
    val totalBytes: Long,
    val freeBytes: Long,
    val usedBytes: Long
) {
    val usedRatio: Float
        get() = if (totalBytes <= 0L) 0f else (usedBytes.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
}

data class StorageAnalysisResult(
    val summary: StorageSummary,
    val categoryBytes: Map<FileCategory, Long>,
    val largestFiles: List<FileItem>,
    val emptyFolders: List<FileItem>
)

data class BatchRenameTemplate(
    val prefix: String = "",
    val suffix: String = "",
    val findText: String = "",
    val replaceText: String = "",
    val addNumbering: Boolean = false,
    val startNumber: Int = 1,
    val padWidth: Int = 2
)

data class TransferProgress(
    val operationName: String,
    val currentItemName: String = "",
    val processedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val processedCount: Int = 0,
    val totalCount: Int = 0,
    val isCompleted: Boolean = false,
    val isCancelled: Boolean = false,
    val errorMessage: String? = null
) {
    val percentage: Int
        get() = when {
            isCompleted -> 100
            totalBytes > 0L -> ((processedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
            totalCount > 0 -> ((processedCount * 100) / totalCount).coerceIn(0, 100)
            else -> 0
        }
}

enum class ClipboardAction {
    COPY,
    MOVE
}

data class FileClipboard(
    val sourcePaths: List<String>,
    val action: ClipboardAction
)
