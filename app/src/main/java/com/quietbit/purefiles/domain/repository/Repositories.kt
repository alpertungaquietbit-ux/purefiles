package com.quietbit.purefiles.domain.repository

import com.quietbit.purefiles.domain.model.ArchiveCreateRequest
import com.quietbit.purefiles.domain.model.ArchiveEntryItem
import com.quietbit.purefiles.domain.model.AppLanguage
import com.quietbit.purefiles.domain.model.AppThemeMode
import com.quietbit.purefiles.domain.model.BatchRenameTemplate
import com.quietbit.purefiles.domain.model.FileCategory
import com.quietbit.purefiles.domain.model.FileItem
import com.quietbit.purefiles.domain.model.FileSortField
import com.quietbit.purefiles.domain.model.LanServerState
import com.quietbit.purefiles.domain.model.NetworkProfile
import com.quietbit.purefiles.domain.model.RemoteFileItem
import com.quietbit.purefiles.domain.model.SortOrder
import com.quietbit.purefiles.domain.model.StorageAnalysisResult
import com.quietbit.purefiles.domain.model.StorageSummary
import com.quietbit.purefiles.domain.model.TransferProgress
import com.quietbit.purefiles.domain.model.UserSettings
import com.quietbit.purefiles.domain.model.ViewMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

interface FileRepository {
    fun getDefaultRootDirectory(): File
    fun hasAllFilesAccess(): Boolean
    suspend fun listDirectory(path: String): Result<List<FileItem>>
    suspend fun listByCategory(category: FileCategory, rootPath: String): Result<List<FileItem>>
    suspend fun getStorageSummary(rootPath: String): StorageSummary
    suspend fun analyzeStorage(rootPath: String): Result<StorageAnalysisResult>
    suspend fun createFolder(parentPath: String, folderName: String): Result<FileItem>
    suspend fun renameItem(path: String, newName: String): Result<FileItem>
    suspend fun batchRename(items: List<FileItem>, template: BatchRenameTemplate): Result<Int>
    suspend fun deleteItems(paths: List<String>): Result<Int>
    fun copyItems(sourcePaths: List<String>, destinationDirPath: String): Flow<TransferProgress>
    fun moveItems(sourcePaths: List<String>, destinationDirPath: String): Flow<TransferProgress>
    suspend fun cleanEmptyFolders(folderPaths: List<String>): Result<Int>

    // Favorites & Recents
    fun observeFavoritePaths(): Flow<Set<String>>
    suspend fun toggleFavorite(item: FileItem)
    suspend fun recordRecentAccess(item: FileItem)
}

interface ArchiveRepository {
    suspend fun listArchiveEntries(
        archivePath: String,
        password: String? = null
    ): Result<List<ArchiveEntryItem>>

    fun extractArchive(
        archivePath: String,
        destinationDirPath: String,
        selectedEntryPaths: Set<String>? = null,
        password: String? = null
    ): Flow<TransferProgress>

    fun createArchive(request: ArchiveCreateRequest): Flow<TransferProgress>
}

interface SettingsRepository {
    val settingsFlow: Flow<UserSettings>
    suspend fun setViewMode(mode: ViewMode)
    suspend fun setSort(field: FileSortField, order: SortOrder)
    suspend fun setShowHiddenFiles(show: Boolean)
    suspend fun setThemeMode(mode: AppThemeMode)
    suspend fun setLanguage(language: AppLanguage)
    suspend fun setUseMidnightIcon(enabled: Boolean)
    suspend fun setProUnlocked(unlocked: Boolean)
}

interface LanServerRepository {
    val serverState: StateFlow<LanServerState>
    suspend fun startServer(rootDirPath: String, port: Int = 8080, pinCode: String? = null): Result<LanServerState>
    suspend fun stopServer()
}

interface RemoteShareRepository {
    fun observeProfiles(): Flow<List<NetworkProfile>>
    suspend fun saveProfile(profile: NetworkProfile): Long
    suspend fun deleteProfile(profileId: Long)
    suspend fun listRemoteDirectory(profile: NetworkProfile, relativePath: String = ""): Result<List<RemoteFileItem>>
    suspend fun downloadRemoteFile(
        profile: NetworkProfile,
        remotePath: String,
        localDestinationDir: File
    ): Result<File>
    suspend fun uploadLocalFile(
        profile: NetworkProfile,
        localFile: File,
        remoteDirectoryPath: String
    ): Result<Unit>
    suspend fun deleteRemoteItem(profile: NetworkProfile, remotePath: String): Result<Unit>
}

data class BillingProductInfo(
    val productId: String,
    val formattedPrice: String
)

interface BillingRepository {
    val isProUnlocked: StateFlow<Boolean>
    val proPrice: StateFlow<String>
    val coffeePrice: StateFlow<String>
    suspend fun refreshPurchases()
    suspend fun purchasePro(activityProvider: () -> android.app.Activity?): Result<Boolean>
    suspend fun purchaseCoffeeTip(activityProvider: () -> android.app.Activity?): Result<Boolean>
}
