package com.quietbit.purefiles.ui.files

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.quietbit.purefiles.domain.model.ArchiveCreateRequest
import com.quietbit.purefiles.domain.model.ArchiveFormat
import com.quietbit.purefiles.domain.model.BatchRenameTemplate
import com.quietbit.purefiles.domain.model.ClipboardAction
import com.quietbit.purefiles.domain.model.CompressionLevel
import com.quietbit.purefiles.domain.model.FileCategory
import com.quietbit.purefiles.domain.model.FileClipboard
import com.quietbit.purefiles.domain.model.FileItem
import com.quietbit.purefiles.domain.model.FileSortField
import com.quietbit.purefiles.domain.model.SortOrder
import com.quietbit.purefiles.domain.model.StorageSummary
import com.quietbit.purefiles.domain.model.TransferProgress
import com.quietbit.purefiles.domain.model.UserSettings
import com.quietbit.purefiles.domain.model.ViewMode
import com.quietbit.purefiles.domain.repository.ArchiveRepository
import com.quietbit.purefiles.domain.repository.FileRepository
import com.quietbit.purefiles.domain.repository.SettingsRepository
import com.quietbit.purefiles.domain.util.FileSorter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class FilesUiState(
    val hasStoragePermission: Boolean = true,
    val sandboxOverride: Boolean = false,
    val rootPath: String = "",
    val currentPath: String = "",
    val activeCategory: FileCategory? = null,
    val searchQuery: String = "",
    val items: List<FileItem> = emptyList(),
    val selectedPaths: Set<String> = emptySet(),
    val favoritePaths: Set<String> = emptySet(),
    val storageSummary: StorageSummary = StorageSummary(0L, 0L, 0L),
    val settings: UserSettings = UserSettings(),
    val clipboard: FileClipboard? = null,
    val activeTransfer: TransferProgress? = null,
    val isLoading: Boolean = false,
    val message: String? = null
)

@HiltViewModel
class FilesViewModel @Inject constructor(
    private val fileRepository: FileRepository,
    private val archiveRepository: ArchiveRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private data class InternalState(
        val hasPermission: Boolean = true,
        val sandboxOverride: Boolean = false,
        val rootPath: String = "",
        val currentPath: String = "",
        val activeCategory: FileCategory? = null,
        val searchQuery: String = "",
        val rawItems: List<FileItem> = emptyList(),
        val selectedPaths: Set<String> = emptySet(),
        val storageSummary: StorageSummary = StorageSummary(0L, 0L, 0L),
        val clipboard: FileClipboard? = null,
        val activeTransfer: TransferProgress? = null,
        val isLoading: Boolean = false,
        val message: String? = null
    )

    private val internal = MutableStateFlow(InternalState())
    private var activeOperationJob: Job? = null

    val uiState: StateFlow<FilesUiState> = combine(
        internal,
        settingsRepository.settingsFlow,
        fileRepository.observeFavoritePaths()
    ) { state, settings, favorites ->
        val sortedItems = FileSorter.filterAndSort(
            items = state.rawItems,
            sortField = settings.sortField,
            sortOrder = settings.sortOrder,
            showHidden = settings.showHiddenFiles,
            searchQuery = state.searchQuery
        )
        FilesUiState(
            hasStoragePermission = state.hasPermission,
            sandboxOverride = state.sandboxOverride,
            rootPath = state.rootPath,
            currentPath = state.currentPath,
            activeCategory = state.activeCategory,
            searchQuery = state.searchQuery,
            items = sortedItems,
            selectedPaths = state.selectedPaths,
            favoritePaths = favorites,
            storageSummary = state.storageSummary,
            settings = settings,
            clipboard = state.clipboard,
            activeTransfer = state.activeTransfer,
            isLoading = state.isLoading,
            message = state.message
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FilesUiState())

    init {
        refreshPermissionAndLoad()
    }

    fun refreshPermissionAndLoad() {
        val permitted = fileRepository.hasAllFilesAccess()
        val root = fileRepository.getDefaultRootDirectory().absolutePath
        internal.update {
            it.copy(
                hasPermission = permitted,
                rootPath = root,
                currentPath = it.currentPath.ifBlank { root }
            )
        }
        if (permitted || internal.value.sandboxOverride) {
            loadCurrentView()
        }
    }

    fun continueInSandboxFolder() {
        val root = fileRepository.getDefaultRootDirectory().absolutePath
        internal.update {
            it.copy(sandboxOverride = true, rootPath = root, currentPath = root)
        }
        loadCurrentView()
    }

    fun loadCurrentView() {
        viewModelScope.launch {
            val snapshot = internal.value
            val root = snapshot.rootPath.ifBlank { fileRepository.getDefaultRootDirectory().absolutePath }
            val current = snapshot.currentPath.ifBlank { root }
            internal.update { it.copy(isLoading = true, rootPath = root, currentPath = current) }

            val summary = fileRepository.getStorageSummary(root)
            val result = if (snapshot.activeCategory != null) {
                fileRepository.listByCategory(snapshot.activeCategory, root)
            } else {
                fileRepository.listDirectory(current)
            }

            result.fold(
                onSuccess = { list ->
                    internal.update {
                        it.copy(
                            rawItems = list,
                            storageSummary = summary,
                            isLoading = false
                        )
                    }
                },
                onFailure = { err ->
                    internal.update {
                        it.copy(
                            rawItems = emptyList(),
                            storageSummary = summary,
                            isLoading = false,
                            message = err.message
                        )
                    }
                }
            )
        }
    }

    fun navigateToDirectory(path: String) {
        internal.update {
            it.copy(
                currentPath = path,
                activeCategory = null,
                selectedPaths = emptySet(),
                searchQuery = ""
            )
        }
        loadCurrentView()
    }

    fun navigateUp(): Boolean {
        val snap = internal.value
        if (snap.activeCategory != null) {
            internal.update { it.copy(activeCategory = null, selectedPaths = emptySet()) }
            loadCurrentView()
            return true
        }
        if (snap.selectedPaths.isNotEmpty()) {
            clearSelection()
            return true
        }
        val currentFile = File(snap.currentPath)
        val rootFile = File(snap.rootPath)
        val parent = currentFile.parentFile
        if (parent != null && currentFile.absolutePath != rootFile.absolutePath && parent.canRead()) {
            navigateToDirectory(parent.absolutePath)
            return true
        }
        return false
    }

    fun selectCategory(category: FileCategory?) {
        val next = if (internal.value.activeCategory == category) null else category
        internal.update { it.copy(activeCategory = next, selectedPaths = emptySet()) }
        loadCurrentView()
    }

    fun setSearchQuery(query: String) {
        internal.update { it.copy(searchQuery = query) }
    }

    fun toggleSelection(path: String) {
        internal.update { state ->
            val updated = state.selectedPaths.toMutableSet()
            if (!updated.add(path)) updated.remove(path)
            state.copy(selectedPaths = updated)
        }
    }

    fun selectAllVisible() {
        val all = uiState.value.items.map { it.path }.toSet()
        internal.update { it.copy(selectedPaths = all) }
    }

    fun clearSelection() {
        internal.update { it.copy(selectedPaths = emptySet()) }
    }

    fun setSort(field: FileSortField, order: SortOrder) {
        viewModelScope.launch { settingsRepository.setSort(field, order) }
    }

    fun toggleViewMode() {
        viewModelScope.launch {
            val next = if (uiState.value.settings.viewMode == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST
            settingsRepository.setViewMode(next)
        }
    }

    fun toggleShowHidden() {
        viewModelScope.launch {
            settingsRepository.setShowHiddenFiles(!uiState.value.settings.showHiddenFiles)
        }
    }

    fun createFolder(name: String) {
        viewModelScope.launch {
            fileRepository.createFolder(internal.value.currentPath, name).fold(
                onSuccess = { loadCurrentView() },
                onFailure = { e -> postMessage(e.message) }
            )
        }
    }

    fun renameSingleItem(path: String, newName: String) {
        viewModelScope.launch {
            fileRepository.renameItem(path, newName).fold(
                onSuccess = {
                    clearSelection()
                    loadCurrentView()
                },
                onFailure = { e -> postMessage(e.message) }
            )
        }
    }

    fun batchRenameSelected(template: BatchRenameTemplate) {
        val selectedItems = uiState.value.items.filter { it.path in internal.value.selectedPaths }
        if (selectedItems.isEmpty()) return
        viewModelScope.launch {
            fileRepository.batchRename(selectedItems, template).fold(
                onSuccess = {
                    clearSelection()
                    loadCurrentView()
                },
                onFailure = { e -> postMessage(e.message) }
            )
        }
    }

    fun deleteSelected() {
        val paths = internal.value.selectedPaths.toList()
        if (paths.isEmpty()) return
        viewModelScope.launch {
            fileRepository.deleteItems(paths).fold(
                onSuccess = {
                    clearSelection()
                    loadCurrentView()
                },
                onFailure = { e -> postMessage(e.message) }
            )
        }
    }

    fun stageClipboard(action: ClipboardAction) {
        val paths = internal.value.selectedPaths.toList()
        if (paths.isEmpty()) return
        internal.update {
            it.copy(
                clipboard = FileClipboard(sourcePaths = paths, action = action),
                selectedPaths = emptySet()
            )
        }
    }

    fun clearClipboard() {
        internal.update { it.copy(clipboard = null) }
    }

    fun pasteClipboardHere() {
        val clip = internal.value.clipboard ?: return
        val destDir = internal.value.currentPath
        activeOperationJob?.cancel()
        activeOperationJob = viewModelScope.launch {
            val flow = when (clip.action) {
                ClipboardAction.COPY -> fileRepository.copyItems(clip.sourcePaths, destDir)
                ClipboardAction.MOVE -> fileRepository.moveItems(clip.sourcePaths, destDir)
            }
            runCatching {
                flow.collect { progress ->
                    internal.update {
                        it.copy(activeTransfer = if (progress.isCompleted) null else progress)
                    }
                }
            }.onSuccess {
                internal.update { it.copy(clipboard = null, activeTransfer = null) }
                loadCurrentView()
            }.onFailure { err ->
                internal.update { it.copy(activeTransfer = null, message = err.message) }
                loadCurrentView()
            }
        }
    }

    fun compressSelected(
        archiveName: String,
        format: ArchiveFormat,
        level: CompressionLevel,
        password: String?
    ) {
        val paths = internal.value.selectedPaths.toList()
        if (paths.isEmpty()) return
        val cleanBase = archiveName.trim().removeSuffix(".${format.defaultExtension}").ifBlank { "archive" }
        val targetFile = File(internal.value.currentPath, "$cleanBase.${format.defaultExtension}")

        activeOperationJob?.cancel()
        activeOperationJob = viewModelScope.launch {
            val req = ArchiveCreateRequest(
                sourcePaths = paths,
                destinationArchivePath = targetFile.absolutePath,
                format = format,
                compressionLevel = level,
                password = password?.takeIf { it.isNotBlank() }
            )
            runCatching {
                archiveRepository.createArchive(req).collect { progress ->
                    internal.update {
                        it.copy(activeTransfer = if (progress.isCompleted) null else progress)
                    }
                }
            }.onSuccess {
                clearSelection()
                internal.update { it.copy(activeTransfer = null, message = targetFile.name) }
                loadCurrentView()
            }.onFailure { err ->
                internal.update { it.copy(activeTransfer = null, message = err.message) }
            }
        }
    }

    fun cancelActiveOperation() {
        activeOperationJob?.cancel()
        activeOperationJob = null
        internal.update { it.copy(activeTransfer = null) }
    }

    fun toggleFavorite(item: FileItem) {
        viewModelScope.launch { fileRepository.toggleFavorite(item) }
    }

    fun recordFileOpened(item: FileItem) {
        viewModelScope.launch { fileRepository.recordRecentAccess(item) }
    }

    fun consumeMessage() {
        internal.update { it.copy(message = null) }
    }

    private fun postMessage(msg: String?) {
        if (!msg.isNullOrBlank()) {
            internal.update { it.copy(message = msg) }
        }
    }
}
