package com.quietbit.purefiles.data.filesystem

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.core.content.ContextCompat
import com.quietbit.purefiles.data.local.FavoriteFileDao
import com.quietbit.purefiles.data.local.FavoriteFileEntity
import com.quietbit.purefiles.data.local.RecentFileDao
import com.quietbit.purefiles.data.local.RecentFileEntity
import com.quietbit.purefiles.domain.model.BatchRenameTemplate
import com.quietbit.purefiles.domain.model.FileCategory
import com.quietbit.purefiles.domain.model.FileItem
import com.quietbit.purefiles.domain.model.StorageAnalysisResult
import com.quietbit.purefiles.domain.model.StorageSummary
import com.quietbit.purefiles.domain.model.TransferProgress
import com.quietbit.purefiles.domain.repository.FileRepository
import com.quietbit.purefiles.domain.util.BatchRenameEngine
import com.quietbit.purefiles.domain.util.FileFormatters
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.PriorityQueue
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FileRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val favoriteFileDao: FavoriteFileDao,
    private val recentFileDao: RecentFileDao
) : FileRepository {

    override fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    override fun getDefaultRootDirectory(): File {
        val extRoot = Environment.getExternalStorageDirectory()
        if (hasAllFilesAccess() && extRoot != null && extRoot.exists() && extRoot.canRead()) {
            return extRoot
        }
        val fallback = File(context.getExternalFilesDir(null) ?: context.filesDir, "Workspace")
        if (!fallback.exists()) {
            fallback.mkdirs()
        }
        return fallback
    }

    override suspend fun listDirectory(path: String): Result<List<FileItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(path)
                require(dir.exists()) { "Directory does not exist: $path" }
                require(dir.isDirectory) { "Not a directory: $path" }
                val children = dir.listFiles() ?: emptyArray()
                children.map { it.toFileItem() }
            }
        }

    override suspend fun listByCategory(
        category: FileCategory,
        rootPath: String
    ): Result<List<FileItem>> = withContext(Dispatchers.IO) {
        runCatching {
            when (category) {
                FileCategory.FAVORITES -> {
                    favoriteFileDao.getAll()
                        .mapNotNull { entity ->
                            val file = File(entity.path)
                            if (file.exists()) file.toFileItem() else null
                        }
                }
                FileCategory.RECENT -> {
                    recentFileDao.getRecent(50)
                        .mapNotNull { entity ->
                            val file = File(entity.path)
                            if (file.exists()) file.toFileItem() else null
                        }
                }
                FileCategory.DOWNLOADS -> {
                    val downloadDir = File(rootPath, Environment.DIRECTORY_DOWNLOADS)
                    if (downloadDir.exists() && downloadDir.isDirectory) {
                        (downloadDir.listFiles() ?: emptyArray()).map { it.toFileItem() }
                    } else {
                        emptyList()
                    }
                }
                else -> {
                    val root = File(rootPath)
                    if (!root.exists()) return@runCatching emptyList()
                    val matched = mutableListOf<FileItem>()
                    walkSafeFiles(root, maxFiles = 5000) { file ->
                        if (file.isFile && FileFormatters.categorizeFileName(file.name) == category) {
                            matched.add(file.toFileItem())
                        }
                    }
                    matched.sortedByDescending { it.lastModified }
                }
            }
        }
    }

    override suspend fun getStorageSummary(rootPath: String): StorageSummary =
        withContext(Dispatchers.IO) {
            runCatching {
                val target = File(rootPath).takeIf { it.exists() } ?: context.filesDir
                val statFs = StatFs(target.absolutePath)
                val total = statFs.totalBytes
                val free = statFs.availableBytes
                val used = (total - free).coerceAtLeast(0L)
                StorageSummary(totalBytes = total, freeBytes = free, usedBytes = used)
            }.getOrDefault(StorageSummary(totalBytes = 0L, freeBytes = 0L, usedBytes = 0L))
        }

    override suspend fun analyzeStorage(rootPath: String): Result<StorageAnalysisResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val summary = getStorageSummary(rootPath)
                val root = File(rootPath)
                val categoryMap = mutableMapOf<FileCategory, Long>()
                val topLargest = PriorityQueue<FileItem>(31, compareBy { it.sizeBytes })
                val emptyFolders = mutableListOf<FileItem>()

                if (root.exists()) {
                    walkSafeTree(
                        dir = root,
                        rootCanonical = root.canonicalPath,
                        onFile = { file ->
                            val size = file.length()
                            val cat = FileFormatters.categorizeFileName(file.name)
                            if (cat != null) {
                                categoryMap[cat] = (categoryMap[cat] ?: 0L) + size
                            }
                            if (size > 0L) {
                                topLargest.offer(file.toFileItem())
                                if (topLargest.size > 30) {
                                    topLargest.poll()
                                }
                            }
                        },
                        onDirectory = { folder ->
                            if (folder.canonicalPath != root.canonicalPath && !folder.name.startsWith(".")) {
                                val list = folder.listFiles()
                                if (list != null && list.isEmpty()) {
                                    emptyFolders.add(folder.toFileItem())
                                }
                            }
                        }
                    )
                }

                StorageAnalysisResult(
                    summary = summary,
                    categoryBytes = categoryMap,
                    largestFiles = topLargest.toList().sortedByDescending { it.sizeBytes },
                    emptyFolders = emptyFolders.sortedBy { it.path }
                )
            }
        }

    override suspend fun createFolder(parentPath: String, folderName: String): Result<FileItem> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanName = BatchRenameEngine.sanitizeFileName(folderName)
                require(cleanName.isNotBlank()) { "Folder name cannot be blank" }
                val target = File(parentPath, cleanName)
                require(!target.exists()) { "Item already exists: $cleanName" }
                check(target.mkdirs()) { "Unable to create directory: $cleanName" }
                target.toFileItem()
            }
        }

    override suspend fun renameItem(path: String, newName: String): Result<FileItem> =
        withContext(Dispatchers.IO) {
            runCatching {
                val source = File(path)
                require(source.exists()) { "Source file not found" }
                val cleanName = BatchRenameEngine.sanitizeFileName(newName)
                require(cleanName.isNotBlank()) { "New name cannot be blank" }
                val target = File(source.parentFile, cleanName)
                if (source.canonicalPath == target.canonicalPath) {
                    return@runCatching source.toFileItem()
                }
                require(!target.exists()) { "Target name already exists: $cleanName" }
                check(source.renameTo(target)) { "Failed to rename ${source.name}" }
                target.toFileItem()
            }
        }

    override suspend fun batchRename(
        items: List<FileItem>,
        template: BatchRenameTemplate
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val plan = BatchRenameEngine.previewRenames(items, template)
            // Two-phase rename prevents temporary collisions when renaming overlapping sequential files
            val tempMappings = mutableListOf<Pair<File, File>>()
            for ((item, finalName) in plan) {
                val src = File(item.path)
                if (!src.exists() || src.name == finalName) continue
                val parent = src.parentFile ?: continue
                val finalTarget = File(parent, finalName)
                val tempFile = File(parent, ".purefiles_tmp_${UUID.randomUUID()}_${src.name}")
                if (src.renameTo(tempFile)) {
                    tempMappings.add(tempFile to finalTarget)
                }
            }
            var renamedCount = 0
            for ((tempFile, finalTarget) in tempMappings) {
                val safeTarget = if (finalTarget.exists()) {
                    resolveNonCollidingTarget(finalTarget)
                } else {
                    finalTarget
                }
                if (tempFile.renameTo(safeTarget)) {
                    renamedCount++
                }
            }
            renamedCount
        }
    }

    override suspend fun deleteItems(paths: List<String>): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                var deleted = 0
                for (path in paths) {
                    val target = File(path)
                    if (target.exists() && target.deleteRecursively()) {
                        favoriteFileDao.deleteByPath(path)
                        recentFileDao.deleteByPath(path)
                        deleted++
                    }
                }
                deleted
            }
        }

    override fun copyItems(
        sourcePaths: List<String>,
        destinationDirPath: String
    ): Flow<TransferProgress> = flow {
        val destDir = File(destinationDirPath)
        if (!destDir.exists()) destDir.mkdirs()

        val sources = sourcePaths.map { File(it) }.filter { it.exists() }
        val totalBytes = sources.sumOf { computeTotalBytes(it) }.coerceAtLeast(1L)
        var copiedBytes = 0L

        emit(
            TransferProgress(
                operationName = "Copy",
                totalBytes = totalBytes,
                totalCount = sources.size
            )
        )

        sources.forEachIndexed { index, src ->
            currentCoroutineContext().ensureActive()
            val target = resolveNonCollidingTarget(File(destDir, src.name))
            require(!isSubdirectory(src, target)) {
                "Cannot copy a folder into itself: ${src.name}"
            }
            copiedBytes = copyRecursivelyWithProgress(
                source = src,
                target = target,
                initialProcessed = copiedBytes,
                totalBytes = totalBytes,
                processedCount = index,
                totalCount = sources.size,
                operationName = "Copy",
                emitProgress = { emit(it) }
            )
        }

        emit(
            TransferProgress(
                operationName = "Copy",
                processedBytes = totalBytes,
                totalBytes = totalBytes,
                processedCount = sources.size,
                totalCount = sources.size,
                isCompleted = true
            )
        )
    }.flowOn(Dispatchers.IO)

    override fun moveItems(
        sourcePaths: List<String>,
        destinationDirPath: String
    ): Flow<TransferProgress> = flow {
        val destDir = File(destinationDirPath)
        if (!destDir.exists()) destDir.mkdirs()

        val sources = sourcePaths.map { File(it) }.filter { it.exists() }
        val totalBytes = sources.sumOf { computeTotalBytes(it) }.coerceAtLeast(1L)
        var movedBytes = 0L

        emit(
            TransferProgress(
                operationName = "Move",
                totalBytes = totalBytes,
                totalCount = sources.size
            )
        )

        sources.forEachIndexed { index, src ->
            currentCoroutineContext().ensureActive()
            val target = resolveNonCollidingTarget(File(destDir, src.name))
            require(!isSubdirectory(src, target)) {
                "Cannot move a folder into itself: ${src.name}"
            }
            val srcSize = computeTotalBytes(src)
            if (src.renameTo(target)) {
                movedBytes += srcSize
                emit(
                    TransferProgress(
                        operationName = "Move",
                        currentItemName = src.name,
                        processedBytes = movedBytes,
                        totalBytes = totalBytes,
                        processedCount = index + 1,
                        totalCount = sources.size
                    )
                )
            } else {
                movedBytes = copyRecursivelyWithProgress(
                    source = src,
                    target = target,
                    initialProcessed = movedBytes,
                    totalBytes = totalBytes,
                    processedCount = index,
                    totalCount = sources.size,
                    operationName = "Move",
                    emitProgress = { emit(it) }
                )
                src.deleteRecursively()
            }
        }

        emit(
            TransferProgress(
                operationName = "Move",
                processedBytes = totalBytes,
                totalBytes = totalBytes,
                processedCount = sources.size,
                totalCount = sources.size,
                isCompleted = true
            )
        )
    }.flowOn(Dispatchers.IO)

    override suspend fun cleanEmptyFolders(folderPaths: List<String>): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                var removed = 0
                for (path in folderPaths) {
                    val dir = File(path)
                    if (dir.exists() && dir.isDirectory && dir.listFiles()?.isEmpty() == true) {
                        if (dir.delete()) {
                            removed++
                        }
                    }
                }
                removed
            }
        }

    override fun observeFavoritePaths(): Flow<Set<String>> =
        favoriteFileDao.observeAll().map { list -> list.map { it.path }.toSet() }

    override suspend fun toggleFavorite(item: FileItem) {
        withContext(Dispatchers.IO) {
            if (favoriteFileDao.isFavorite(item.path)) {
                favoriteFileDao.deleteByPath(item.path)
            } else {
                favoriteFileDao.upsert(
                    FavoriteFileEntity(
                        path = item.path,
                        name = item.name,
                        isDirectory = item.isDirectory,
                        addedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    override suspend fun recordRecentAccess(item: FileItem) {
        if (item.isDirectory) return
        withContext(Dispatchers.IO) {
            recentFileDao.upsert(
                RecentFileEntity(
                    path = item.path,
                    name = item.name,
                    mimeType = item.mimeType,
                    sizeBytes = item.sizeBytes,
                    accessedAt = System.currentTimeMillis()
                )
            )
            recentFileDao.trimOldEntries()
        }
    }

    private suspend fun copyRecursivelyWithProgress(
        source: File,
        target: File,
        initialProcessed: Long,
        totalBytes: Long,
        processedCount: Int,
        totalCount: Int,
        operationName: String,
        emitProgress: suspend (TransferProgress) -> Unit
    ): Long {
        var processed = initialProcessed
        if (source.isDirectory) {
            target.mkdirs()
            val children = source.listFiles() ?: emptyArray()
            for (child in children) {
                currentCoroutineContext().ensureActive()
                processed = copyRecursivelyWithProgress(
                    source = child,
                    target = File(target, child.name),
                    initialProcessed = processed,
                    totalBytes = totalBytes,
                    processedCount = processedCount,
                    totalCount = totalCount,
                    operationName = operationName,
                    emitProgress = emitProgress
                )
            }
        } else {
            target.parentFile?.mkdirs()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
            try {
                FileInputStream(source).use { input ->
                    FileOutputStream(target).use { output ->
                        var read = input.read(buffer)
                        var lastEmit = 0L
                        while (read >= 0) {
                            currentCoroutineContext().ensureActive()
                            if (read > 0) {
                                output.write(buffer, 0, read)
                                processed += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= 80L) {
                                    lastEmit = now
                                    emitProgress(
                                        TransferProgress(
                                            operationName = operationName,
                                            currentItemName = source.name,
                                            processedBytes = processed,
                                            totalBytes = totalBytes,
                                            processedCount = processedCount,
                                            totalCount = totalCount
                                        )
                                    )
                                }
                            }
                            read = input.read(buffer)
                        }
                    }
                }
            } catch (ce: CancellationException) {
                target.delete()
                throw ce
            }
        }
        return processed
    }

    private fun computeTotalBytes(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return (file.listFiles() ?: emptyArray()).sumOf { computeTotalBytes(it) }
    }

    private fun isSubdirectory(sourceDir: File, destinationTarget: File): Boolean {
        if (!sourceDir.isDirectory) return false
        val srcCanonical = sourceDir.canonicalPath
        val dstCanonical = destinationTarget.canonicalPath
        return dstCanonical == srcCanonical || dstCanonical.startsWith(srcCanonical + File.separator)
    }

    private fun resolveNonCollidingTarget(desired: File): File {
        if (!desired.exists()) return desired
        val parent = desired.parentFile ?: return desired
        val name = desired.name
        val dot = name.lastIndexOf('.')
        val base = if (!desired.isDirectory && dot > 0) name.substring(0, dot) else name
        val ext = if (!desired.isDirectory && dot > 0) name.substring(dot) else ""
        var counter = 1
        while (true) {
            val candidate = File(parent, "${base} ($counter)$ext")
            if (!candidate.exists()) return candidate
            counter++
        }
    }

    private suspend fun walkSafeFiles(
        root: File,
        maxFiles: Int,
        onFile: (File) -> Unit
    ) {
        var visited = 0
        val queue = ArrayDeque<File>()
        queue.add(root)
        while (queue.isNotEmpty() && visited < maxFiles) {
            currentCoroutineContext().ensureActive()
            val current = queue.removeFirst()
            val children = current.listFiles() ?: continue
            for (child in children) {
                if (child.isDirectory) {
                    if (!shouldSkipSystemFolder(child)) {
                        queue.addLast(child)
                    }
                } else {
                    visited++
                    onFile(child)
                    if (visited >= maxFiles) break
                }
            }
        }
    }

    private suspend fun walkSafeTree(
        dir: File,
        rootCanonical: String,
        onFile: (File) -> Unit,
        onDirectory: (File) -> Unit
    ) {
        currentCoroutineContext().ensureActive()
        val children = dir.listFiles() ?: return
        onDirectory(dir)
        for (child in children) {
            if (child.isDirectory) {
                if (!shouldSkipSystemFolder(child)) {
                    walkSafeTree(child, rootCanonical, onFile, onDirectory)
                }
            } else {
                onFile(child)
            }
        }
    }

    private fun shouldSkipSystemFolder(dir: File): Boolean {
        val pathNormalized = dir.absolutePath.replace('\\', '/')
        return pathNormalized.endsWith("/Android/data") ||
            pathNormalized.endsWith("/Android/obb") ||
            dir.name == ".thumbnails"
    }

    companion object {
        fun File.toFileItem(): FileItem {
            val isDir = isDirectory
            val childrenCount = if (isDir) (list()?.size ?: 0) else 0
            return FileItem(
                path = absolutePath,
                name = name,
                isDirectory = isDir,
                sizeBytes = if (isDir) 0L else length(),
                lastModified = lastModified(),
                extension = if (isDir) "" else FileFormatters.extractExtension(name),
                mimeType = if (isDir) "inode/directory" else FileFormatters.detectMimeType(name),
                isHidden = name.startsWith("."),
                childCount = childrenCount
            )
        }
    }
}
