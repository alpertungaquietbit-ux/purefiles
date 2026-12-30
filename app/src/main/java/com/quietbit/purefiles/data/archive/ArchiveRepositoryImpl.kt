package com.quietbit.purefiles.data.archive

import com.github.junrar.Archive
import com.github.junrar.exception.RarException
import com.quietbit.purefiles.domain.model.ArchiveCreateRequest
import com.quietbit.purefiles.domain.model.ArchiveEntryItem
import com.quietbit.purefiles.domain.model.ArchiveFormat
import com.quietbit.purefiles.domain.model.ArchivePasswordRequiredException
import com.quietbit.purefiles.domain.model.CompressionLevel
import com.quietbit.purefiles.domain.model.InvalidArchivePasswordException
import com.quietbit.purefiles.domain.model.TransferProgress
import com.quietbit.purefiles.domain.repository.ArchiveRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.apache.commons.compress.PasswordRequiredException
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZMethod
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ArchiveRepositoryImpl @Inject constructor() : ArchiveRepository {

    override suspend fun listArchiveEntries(
        archivePath: String,
        password: String?
    ): Result<List<ArchiveEntryItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val archiveFile = File(archivePath)
            require(archiveFile.exists() && archiveFile.isFile) { "Archive not found: $archivePath" }
            val format = ArchiveFormat.fromFileName(archiveFile.name)
                ?: throw IllegalArgumentException("Unsupported archive format: ${archiveFile.name}")

            val rawEntries = when (format) {
                ArchiveFormat.ZIP -> listZipEntries(archiveFile, password)
                ArchiveFormat.SEVEN_Z -> listSevenZEntries(archiveFile, password)
                ArchiveFormat.TAR -> listTarEntries(archiveFile, gzipped = false)
                ArchiveFormat.TAR_GZ -> listTarEntries(archiveFile, gzipped = true)
                ArchiveFormat.RAR -> listRarEntries(archiveFile, password)
            }
            synthesizeVirtualDirectories(rawEntries)
        }
    }

    override fun extractArchive(
        archivePath: String,
        destinationDirPath: String,
        selectedEntryPaths: Set<String>?,
        password: String?
    ): Flow<TransferProgress> = flow {
        val archiveFile = File(archivePath)
        require(archiveFile.exists() && archiveFile.isFile) { "Archive not found: $archivePath" }
        val destinationDir = File(destinationDirPath)
        if (!destinationDir.exists()) destinationDir.mkdirs()

        val format = ArchiveFormat.fromFileName(archiveFile.name)
            ?: throw IllegalArgumentException("Unsupported archive format: ${archiveFile.name}")

        val normalizedFilter = selectedEntryPaths?.map { ZipSlipGuard.normalizeArchiveEntryPath(it) }?.toSet()

        emit(TransferProgress(operationName = "Extract", currentItemName = archiveFile.name))

        when (format) {
            ArchiveFormat.ZIP -> extractZip(archiveFile, destinationDir, normalizedFilter, password) { emit(it) }
            ArchiveFormat.SEVEN_Z -> extractSevenZ(archiveFile, destinationDir, normalizedFilter, password) { emit(it) }
            ArchiveFormat.TAR -> extractTar(archiveFile, destinationDir, normalizedFilter, gzipped = false) { emit(it) }
            ArchiveFormat.TAR_GZ -> extractTar(archiveFile, destinationDir, normalizedFilter, gzipped = true) { emit(it) }
            ArchiveFormat.RAR -> extractRar(archiveFile, destinationDir, normalizedFilter, password) { emit(it) }
        }

        emit(
            TransferProgress(
                operationName = "Extract",
                currentItemName = archiveFile.name,
                processedBytes = 100L,
                totalBytes = 100L,
                isCompleted = true
            )
        )
    }.flowOn(Dispatchers.IO)

    override fun createArchive(request: ArchiveCreateRequest): Flow<TransferProgress> = flow {
        val sources = request.sourcePaths.map { File(it) }.filter { it.exists() }
        require(sources.isNotEmpty()) { "No valid source files selected for archiving" }

        val destFile = File(request.destinationArchivePath)
        destFile.parentFile?.mkdirs()
        if (destFile.exists()) destFile.delete()

        emit(TransferProgress(operationName = "Compress", currentItemName = destFile.name))

        when (request.format) {
            ArchiveFormat.ZIP -> createZipArchive(sources, destFile, request) { emit(it) }
            ArchiveFormat.SEVEN_Z -> createSevenZArchive(sources, destFile, request) { emit(it) }
            ArchiveFormat.TAR_GZ -> createTarGzArchive(sources, destFile) { emit(it) }
            else -> throw IllegalArgumentException("Creating ${request.format} archives is not supported")
        }

        emit(
            TransferProgress(
                operationName = "Compress",
                currentItemName = destFile.name,
                processedBytes = 100L,
                totalBytes = 100L,
                isCompleted = true
            )
        )
    }.flowOn(Dispatchers.IO)

    // ==================== ZIP (Zip4j with AES-256) ====================

    private fun listZipEntries(file: File, password: String?): List<ArchiveEntryItem> {
        val zipFile = ZipFile(file)
        if (!password.isNullOrEmpty()) {
            zipFile.setPassword(password.toCharArray())
        }
        return try {
            zipFile.fileHeaders.mapNotNull { header ->
                val normalized = ZipSlipGuard.normalizeArchiveEntryPath(header.fileName)
                if (normalized.isBlank()) return@mapNotNull null
                toEntryItem(
                    normalizedPath = normalized,
                    isDirectory = header.isDirectory,
                    sizeBytes = header.uncompressedSize.coerceAtLeast(0L),
                    compressedSizeBytes = header.compressedSize.coerceAtLeast(0L),
                    lastModified = header.lastModifiedTimeEpoch,
                    isEncrypted = header.isEncrypted
                )
            }
        } catch (ze: ZipException) {
            throw translateZipException(ze, password)
        } finally {
            runCatching { zipFile.close() }
        }
    }

    private suspend fun extractZip(
        archiveFile: File,
        destinationDir: File,
        filter: Set<String>?,
        password: String?,
        emitProgress: suspend (TransferProgress) -> Unit
    ) {
        val zipFile = ZipFile(archiveFile)
        try {
            if (zipFile.isEncrypted) {
                if (password.isNullOrEmpty()) {
                    throw ArchivePasswordRequiredException()
                }
                zipFile.setPassword(password.toCharArray())
            }
            val headers = zipFile.fileHeaders
            // Pre-validate every matching entry against Zip Slip BEFORE writing any bytes to disk
            val matchingHeaders = headers.filter { header ->
                val norm = ZipSlipGuard.normalizeArchiveEntryPath(header.fileName)
                norm.isNotBlank() && matchesSelection(norm, filter)
            }
            for (header in matchingHeaders) {
                ZipSlipGuard.resolveSafeDestination(destinationDir, header.fileName)
            }

            val totalBytes = matchingHeaders.sumOf { it.uncompressedSize.coerceAtLeast(0L) }.coerceAtLeast(1L)
            var extractedBytes = 0L
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)

            matchingHeaders.forEachIndexed { index, header ->
                currentCoroutineContext().ensureActive()
                val safeTarget = ZipSlipGuard.resolveSafeDestination(destinationDir, header.fileName)
                if (header.isDirectory) {
                    safeTarget.mkdirs()
                } else {
                    if (header.isEncrypted && password.isNullOrEmpty()) {
                        throw ArchivePasswordRequiredException()
                    }
                    safeTarget.parentFile?.mkdirs()
                    zipFile.getInputStream(header).use { input ->
                        FileOutputStream(safeTarget).use { output ->
                            var read = input.read(buffer)
                            while (read >= 0) {
                                currentCoroutineContext().ensureActive()
                                if (read > 0) {
                                    output.write(buffer, 0, read)
                                    extractedBytes += read
                                }
                                read = input.read(buffer)
                            }
                        }
                    }
                    emitProgress(
                        TransferProgress(
                            operationName = "Extract",
                            currentItemName = safeTarget.name,
                            processedBytes = extractedBytes,
                            totalBytes = totalBytes,
                            processedCount = index + 1,
                            totalCount = matchingHeaders.size
                        )
                    )
                }
            }
        } catch (ze: ZipException) {
            throw translateZipException(ze, password)
        } finally {
            runCatching { zipFile.close() }
        }
    }

    private suspend fun createZipArchive(
        sources: List<File>,
        destFile: File,
        request: ArchiveCreateRequest,
        emitProgress: suspend (TransferProgress) -> Unit
    ) {
        val hasPassword = !request.password.isNullOrEmpty()
        val zipFile = if (hasPassword) {
            ZipFile(destFile, request.password!!.toCharArray())
        } else {
            ZipFile(destFile)
        }

        val params = ZipParameters().apply {
            compressionMethod = CompressionMethod.DEFLATE
            compressionLevel = when (request.compressionLevel) {
                CompressionLevel.FAST -> net.lingala.zip4j.model.enums.CompressionLevel.FASTEST
                CompressionLevel.NORMAL -> net.lingala.zip4j.model.enums.CompressionLevel.NORMAL
                CompressionLevel.ULTRA -> net.lingala.zip4j.model.enums.CompressionLevel.ULTRA
            }
            if (hasPassword) {
                isEncryptFiles = true
                encryptionMethod = EncryptionMethod.AES
                aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
            }
        }

        try {
            sources.forEachIndexed { index, src ->
                currentCoroutineContext().ensureActive()
                emitProgress(
                    TransferProgress(
                        operationName = "Compress",
                        currentItemName = src.name,
                        processedCount = index,
                        totalCount = sources.size
                    )
                )
                if (src.isDirectory) {
                    zipFile.addFolder(src, params)
                } else {
                    zipFile.addFile(src, params)
                }
            }
        } finally {
            runCatching { zipFile.close() }
        }
    }

    private fun translateZipException(ze: ZipException, password: String?): Throwable {
        val msg = ze.message.orEmpty()
        return when {
            ze.type == ZipException.Type.WRONG_PASSWORD || msg.contains("Wrong password", ignoreCase = true) -> {
                if (password.isNullOrEmpty()) ArchivePasswordRequiredException()
                else InvalidArchivePasswordException("Incorrect ZIP password")
            }
            msg.contains("empty or null password", ignoreCase = true) -> ArchivePasswordRequiredException()
            else -> ze
        }
    }

    // ==================== 7z (Commons Compress + XZ) ====================

    private fun listSevenZEntries(file: File, password: String?): List<ArchiveEntryItem> {
        val builder = SevenZFile.builder().setFile(file)
        if (!password.isNullOrEmpty()) {
            builder.setPassword(password.toCharArray())
        }
        return try {
            builder.get().use { sevenZ ->
                sevenZ.entries.mapNotNull { entry ->
                    val name = entry.name ?: return@mapNotNull null
                    val normalized = ZipSlipGuard.normalizeArchiveEntryPath(name)
                    if (normalized.isBlank()) return@mapNotNull null
                    toEntryItem(
                        normalizedPath = normalized,
                        isDirectory = entry.isDirectory,
                        sizeBytes = entry.size.coerceAtLeast(0L),
                        compressedSizeBytes = entry.size.coerceAtLeast(0L),
                        lastModified = if (entry.hasLastModifiedDate) entry.lastModifiedDate.time else 0L,
                        isEncrypted = false
                    )
                }
            }
        } catch (pre: PasswordRequiredException) {
            throw ArchivePasswordRequiredException(pre.message ?: "7z password required")
        } catch (ioe: Exception) {
            if (ioe.message?.contains("password", ignoreCase = true) == true ||
                ioe.message?.contains("encrypted", ignoreCase = true) == true
            ) {
                if (password.isNullOrEmpty()) throw ArchivePasswordRequiredException()
                else throw InvalidArchivePasswordException()
            }
            throw ioe
        }
    }

    private suspend fun extractSevenZ(
        archiveFile: File,
        destinationDir: File,
        filter: Set<String>?,
        password: String?,
        emitProgress: suspend (TransferProgress) -> Unit
    ) {
        val builder = SevenZFile.builder().setFile(archiveFile)
        if (!password.isNullOrEmpty()) {
            builder.setPassword(password.toCharArray())
        }
        try {
            // Pass 1: validate all matching entries for Zip Slip before writing
            builder.get().use { validator ->
                for (entry in validator.entries) {
                    val rawName = entry.name ?: continue
                    val norm = ZipSlipGuard.normalizeArchiveEntryPath(rawName)
                    if (norm.isNotBlank() && matchesSelection(norm, filter)) {
                        ZipSlipGuard.resolveSafeDestination(destinationDir, rawName)
                    }
                }
            }

            // Pass 2: stream extract
            val readerBuilder = SevenZFile.builder().setFile(archiveFile)
            if (!password.isNullOrEmpty()) {
                readerBuilder.setPassword(password.toCharArray())
            }
            readerBuilder.get().use { sevenZ ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
                var extractedBytes = 0L
                var entry: SevenZArchiveEntry? = sevenZ.nextEntry
                while (entry != null) {
                    currentCoroutineContext().ensureActive()
                    val rawName = entry.name
                    if (!rawName.isNullOrBlank()) {
                        val norm = ZipSlipGuard.normalizeArchiveEntryPath(rawName)
                        if (norm.isNotBlank() && matchesSelection(norm, filter)) {
                            val safeTarget = ZipSlipGuard.resolveSafeDestination(destinationDir, rawName)
                            if (entry.isDirectory) {
                                safeTarget.mkdirs()
                            } else {
                                safeTarget.parentFile?.mkdirs()
                                FileOutputStream(safeTarget).use { output ->
                                    var read = sevenZ.read(buffer)
                                    while (read >= 0) {
                                        currentCoroutineContext().ensureActive()
                                        if (read > 0) {
                                            output.write(buffer, 0, read)
                                            extractedBytes += read
                                        }
                                        read = sevenZ.read(buffer)
                                    }
                                }
                                emitProgress(
                                    TransferProgress(
                                        operationName = "Extract",
                                        currentItemName = safeTarget.name,
                                        processedBytes = extractedBytes,
                                        totalBytes = (extractedBytes + 1L)
                                    )
                                )
                            }
                        }
                    }
                    entry = sevenZ.nextEntry
                }
            }
        } catch (pre: PasswordRequiredException) {
            throw ArchivePasswordRequiredException(pre.message ?: "7z password required")
        }
    }

    private suspend fun createSevenZArchive(
        sources: List<File>,
        destFile: File,
        request: ArchiveCreateRequest,
        emitProgress: suspend (TransferProgress) -> Unit
    ) {
        val allEntries = collectFilesForArchive(sources)
        val totalBytes = allEntries.sumOf { if (it.first.isFile) it.first.length() else 0L }.coerceAtLeast(1L)
        var writtenBytes = 0L
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)

        SevenZOutputFile(destFile).use { sevenZOut ->
            val method = when (request.compressionLevel) {
                CompressionLevel.FAST -> SevenZMethod.DEFLATE
                CompressionLevel.NORMAL, CompressionLevel.ULTRA -> SevenZMethod.LZMA2
            }
            sevenZOut.setContentCompression(method)

            allEntries.forEachIndexed { index, (file, relativePath) ->
                currentCoroutineContext().ensureActive()
                val entryName = if (file.isDirectory && !relativePath.endsWith("/")) "$relativePath/" else relativePath
                val archiveEntry = sevenZOut.createArchiveEntry(file, entryName)
                sevenZOut.putArchiveEntry(archiveEntry)
                if (file.isFile) {
                    FileInputStream(file).use { input ->
                        var read = input.read(buffer)
                        while (read >= 0) {
                            currentCoroutineContext().ensureActive()
                            if (read > 0) {
                                sevenZOut.write(buffer, 0, read)
                                writtenBytes += read
                            }
                            read = input.read(buffer)
                        }
                    }
                }
                sevenZOut.closeArchiveEntry()
                emitProgress(
                    TransferProgress(
                        operationName = "Compress",
                        currentItemName = file.name,
                        processedBytes = writtenBytes,
                        totalBytes = totalBytes,
                        processedCount = index + 1,
                        totalCount = allEntries.size
                    )
                )
            }
            sevenZOut.finish()
        }
    }

    // ==================== TAR / TAR.GZ ====================

    private fun listTarEntries(file: File, gzipped: Boolean): List<ArchiveEntryItem> {
        val items = mutableListOf<ArchiveEntryItem>()
        openTarInputStream(file, gzipped).use { tarIn ->
            var entry: TarArchiveEntry? = tarIn.nextEntry
            while (entry != null) {
                val normalized = ZipSlipGuard.normalizeArchiveEntryPath(entry.name)
                if (normalized.isNotBlank()) {
                    items.add(
                        toEntryItem(
                            normalizedPath = normalized,
                            isDirectory = entry.isDirectory,
                            sizeBytes = entry.size.coerceAtLeast(0L),
                            compressedSizeBytes = entry.size.coerceAtLeast(0L),
                            lastModified = entry.modTime.time,
                            isEncrypted = false
                        )
                    )
                }
                entry = tarIn.nextEntry
            }
        }
        return items
    }

    private suspend fun extractTar(
        archiveFile: File,
        destinationDir: File,
        filter: Set<String>?,
        gzipped: Boolean,
        emitProgress: suspend (TransferProgress) -> Unit
    ) {
        // Pass 1: Pre-validate Zip Slip
        openTarInputStream(archiveFile, gzipped).use { validator ->
            var entry: TarArchiveEntry? = validator.nextEntry
            while (entry != null) {
                val norm = ZipSlipGuard.normalizeArchiveEntryPath(entry.name)
                if (norm.isNotBlank() && matchesSelection(norm, filter)) {
                    ZipSlipGuard.resolveSafeDestination(destinationDir, entry.name)
                }
                entry = validator.nextEntry
            }
        }

        // Pass 2: Extract
        openTarInputStream(archiveFile, gzipped).use { tarIn ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
            var extractedBytes = 0L
            var entry: TarArchiveEntry? = tarIn.nextEntry
            while (entry != null) {
                currentCoroutineContext().ensureActive()
                val norm = ZipSlipGuard.normalizeArchiveEntryPath(entry.name)
                if (norm.isNotBlank() && matchesSelection(norm, filter)) {
                    val safeTarget = ZipSlipGuard.resolveSafeDestination(destinationDir, entry.name)
                    if (entry.isDirectory) {
                        safeTarget.mkdirs()
                    } else {
                        safeTarget.parentFile?.mkdirs()
                        FileOutputStream(safeTarget).use { output ->
                            var read = tarIn.read(buffer)
                            while (read >= 0) {
                                currentCoroutineContext().ensureActive()
                                if (read > 0) {
                                    output.write(buffer, 0, read)
                                    extractedBytes += read
                                }
                                read = tarIn.read(buffer)
                            }
                        }
                        emitProgress(
                            TransferProgress(
                                operationName = "Extract",
                                currentItemName = safeTarget.name,
                                processedBytes = extractedBytes,
                                totalBytes = extractedBytes + 1L
                            )
                        )
                    }
                }
                entry = tarIn.nextEntry
            }
        }
    }

    private suspend fun createTarGzArchive(
        sources: List<File>,
        destFile: File,
        emitProgress: suspend (TransferProgress) -> Unit
    ) {
        val allEntries = collectFilesForArchive(sources)
        val totalBytes = allEntries.sumOf { if (it.first.isFile) it.first.length() else 0L }.coerceAtLeast(1L)
        var writtenBytes = 0L
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)

        TarArchiveOutputStream(
            GzipCompressorOutputStream(BufferedOutputStream(FileOutputStream(destFile)))
        ).use { tarOut ->
            tarOut.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
            tarOut.setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)

            allEntries.forEachIndexed { index, (file, relativePath) ->
                currentCoroutineContext().ensureActive()
                val entryName = if (file.isDirectory && !relativePath.endsWith("/")) "$relativePath/" else relativePath
                val tarEntry = TarArchiveEntry(file, entryName)
                tarOut.putArchiveEntry(tarEntry)
                if (file.isFile) {
                    FileInputStream(file).use { input ->
                        var read = input.read(buffer)
                        while (read >= 0) {
                            currentCoroutineContext().ensureActive()
                            if (read > 0) {
                                tarOut.write(buffer, 0, read)
                                writtenBytes += read
                            }
                            read = input.read(buffer)
                        }
                    }
                }
                tarOut.closeArchiveEntry()
                emitProgress(
                    TransferProgress(
                        operationName = "Compress",
                        currentItemName = file.name,
                        processedBytes = writtenBytes,
                        totalBytes = totalBytes,
                        processedCount = index + 1,
                        totalCount = allEntries.size
                    )
                )
            }
            tarOut.finish()
        }
    }

    private fun openTarInputStream(file: File, gzipped: Boolean): TarArchiveInputStream {
        val base = BufferedInputStream(FileInputStream(file))
        val stream = if (gzipped) GzipCompressorInputStream(base) else base
        return TarArchiveInputStream(stream)
    }

    // ==================== RAR (Junrar) ====================

    private fun listRarEntries(file: File, password: String?): List<ArchiveEntryItem> {
        return try {
            val rarArchive = if (password.isNullOrEmpty()) Archive(file) else Archive(file, password)
            rarArchive.use { archive ->
                if (archive.isEncrypted && password.isNullOrEmpty()) {
                    throw ArchivePasswordRequiredException()
                }
                archive.fileHeaders.mapNotNull { fh ->
                    val rawName = fh.fileName.orEmpty()
                    val normalized = ZipSlipGuard.normalizeArchiveEntryPath(rawName)
                    if (normalized.isBlank()) return@mapNotNull null
                    toEntryItem(
                        normalizedPath = normalized,
                        isDirectory = fh.isDirectory,
                        sizeBytes = fh.fullUnpackSize.coerceAtLeast(0L),
                        compressedSizeBytes = fh.fullPackSize.coerceAtLeast(0L),
                        lastModified = fh.mTime?.time ?: 0L,
                        isEncrypted = fh.isEncrypted
                    )
                }
            }
        } catch (re: RarException) {
            if (password.isNullOrEmpty()) throw ArchivePasswordRequiredException(re.message ?: "RAR password required")
            else throw InvalidArchivePasswordException(re.message ?: "Invalid RAR password")
        }
    }

    private suspend fun extractRar(
        archiveFile: File,
        destinationDir: File,
        filter: Set<String>?,
        password: String?,
        emitProgress: suspend (TransferProgress) -> Unit
    ) {
        try {
            val rarArchive = if (password.isNullOrEmpty()) Archive(archiveFile) else Archive(archiveFile, password)
            rarArchive.use { archive ->
                if (archive.isEncrypted && password.isNullOrEmpty()) {
                    throw ArchivePasswordRequiredException()
                }
                val matching = archive.fileHeaders.filter { fh ->
                    val norm = ZipSlipGuard.normalizeArchiveEntryPath(fh.fileName.orEmpty())
                    norm.isNotBlank() && matchesSelection(norm, filter)
                }
                for (fh in matching) {
                    if (fh.isEncrypted && password.isNullOrEmpty()) {
                        throw ArchivePasswordRequiredException()
                    }
                    ZipSlipGuard.resolveSafeDestination(destinationDir, fh.fileName)
                }
                matching.forEachIndexed { index, fh ->
                    currentCoroutineContext().ensureActive()
                    val safeTarget = ZipSlipGuard.resolveSafeDestination(destinationDir, fh.fileName)
                    if (fh.isDirectory) {
                        safeTarget.mkdirs()
                    } else {
                        safeTarget.parentFile?.mkdirs()
                        FileOutputStream(safeTarget).use { out ->
                            archive.extractFile(fh, out)
                        }
                        emitProgress(
                            TransferProgress(
                                operationName = "Extract",
                                currentItemName = safeTarget.name,
                                processedCount = index + 1,
                                totalCount = matching.size
                            )
                        )
                    }
                }
            }
        } catch (re: RarException) {
            if (password.isNullOrEmpty()) throw ArchivePasswordRequiredException(re.message ?: "RAR password required")
            else throw InvalidArchivePasswordException(re.message ?: "Invalid RAR password")
        }
    }

    // ==================== Shared Helpers ====================

    private fun toEntryItem(
        normalizedPath: String,
        isDirectory: Boolean,
        sizeBytes: Long,
        compressedSizeBytes: Long,
        lastModified: Long,
        isEncrypted: Boolean
    ): ArchiveEntryItem {
        val lastSlash = normalizedPath.lastIndexOf('/')
        val name = if (lastSlash >= 0) normalizedPath.substring(lastSlash + 1) else normalizedPath
        val parentPath = if (lastSlash >= 0) normalizedPath.substring(0, lastSlash) else ""
        return ArchiveEntryItem(
            entryPath = normalizedPath,
            name = name,
            parentPath = parentPath,
            isDirectory = isDirectory,
            sizeBytes = sizeBytes,
            compressedSizeBytes = compressedSizeBytes,
            lastModified = lastModified,
            isEncrypted = isEncrypted
        )
    }

    /**
     * Some archives store only file paths (e.g., "docs/sub/report.pdf") without explicit directory headers.
     * Synthesizes missing ancestor directories so folder-by-folder archive navigation always works cleanly.
     */
    private fun synthesizeVirtualDirectories(entries: List<ArchiveEntryItem>): List<ArchiveEntryItem> {
        val byPath = linkedMapOf<String, ArchiveEntryItem>()
        for (entry in entries) {
            byPath[entry.entryPath] = entry
            var parent = entry.parentPath
            while (parent.isNotEmpty()) {
                if (!byPath.containsKey(parent)) {
                    val slash = parent.lastIndexOf('/')
                    val dirName = if (slash >= 0) parent.substring(slash + 1) else parent
                    val grandParent = if (slash >= 0) parent.substring(0, slash) else ""
                    byPath[parent] = ArchiveEntryItem(
                        entryPath = parent,
                        name = dirName,
                        parentPath = grandParent,
                        isDirectory = true,
                        sizeBytes = 0L,
                        compressedSizeBytes = 0L,
                        lastModified = entry.lastModified,
                        isEncrypted = entry.isEncrypted
                    )
                }
                val slash = parent.lastIndexOf('/')
                parent = if (slash >= 0) parent.substring(0, slash) else ""
            }
        }
        return byPath.values.sortedWith(
            compareByDescending<ArchiveEntryItem> { it.isDirectory }
                .thenBy { it.name.lowercase() }
        )
    }

    private fun matchesSelection(normalizedEntryPath: String, filter: Set<String>?): Boolean {
        if (filter == null) return true
        return filter.any { selected ->
            normalizedEntryPath == selected || normalizedEntryPath.startsWith("$selected/")
        }
    }

    private fun collectFilesForArchive(sources: List<File>): List<Pair<File, String>> {
        val result = mutableListOf<Pair<File, String>>()
        fun walk(current: File, prefix: String) {
            val relPath = if (prefix.isEmpty()) current.name else "$prefix/${current.name}"
            result.add(current to relPath)
            if (current.isDirectory) {
                val children = current.listFiles() ?: emptyArray()
                for (child in children) {
                    walk(child, relPath)
                }
            }
        }
        for (src in sources) {
            walk(src, "")
        }
        return result
    }
}
