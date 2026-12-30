package com.quietbit.purefiles.ui.archive

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.quietbit.purefiles.domain.model.ArchiveEntryItem
import com.quietbit.purefiles.domain.model.ArchivePasswordRequiredException
import com.quietbit.purefiles.domain.model.InvalidArchivePasswordException
import com.quietbit.purefiles.domain.model.TransferProgress
import com.quietbit.purefiles.domain.repository.ArchiveRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class ArchiveViewerUiState(
    val archivePath: String = "",
    val archiveName: String = "",
    val currentFolder: String = "",
    val allEntries: List<ArchiveEntryItem> = emptyList(),
    val visibleEntries: List<ArchiveEntryItem> = emptyList(),
    val password: String? = null,
    val requiresPasswordPrompt: Boolean = false,
    val activeTransfer: TransferProgress? = null,
    val isLoading: Boolean = false,
    val message: String? = null
)

@HiltViewModel
class ArchiveViewModel @Inject constructor(
    private val archiveRepository: ArchiveRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ArchiveViewerUiState())
    val uiState: StateFlow<ArchiveViewerUiState> = _uiState.asStateFlow()

    private var pendingExtractSelection: Set<String>? = null
    private var pendingExtractTriggered: Boolean = false
    private var extractJob: Job? = null

    fun openArchive(path: String, password: String? = null) {
        val file = File(path)
        _uiState.update {
            it.copy(
                archivePath = path,
                archiveName = file.name,
                currentFolder = "",
                password = password ?: it.password,
                isLoading = true,
                requiresPasswordPrompt = false
            )
        }
        viewModelScope.launch {
            val effectivePwd = password ?: _uiState.value.password
            archiveRepository.listArchiveEntries(path, effectivePwd).fold(
                onSuccess = { entries ->
                    _uiState.update { state ->
                        state.copy(
                            allEntries = entries,
                            visibleEntries = filterFolder(entries, ""),
                            isLoading = false,
                            requiresPasswordPrompt = false
                        )
                    }
                    if (pendingExtractTriggered) {
                        val sel = pendingExtractSelection
                        pendingExtractTriggered = false
                        pendingExtractSelection = null
                        extractEntries(sel)
                    }
                },
                onFailure = { err ->
                    val needsPwd = err is ArchivePasswordRequiredException || err is InvalidArchivePasswordException
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            requiresPasswordPrompt = needsPwd,
                            message = if (needsPwd && password != null) err.message else if (!needsPwd) err.message else null
                        )
                    }
                }
            )
        }
    }

    fun submitPassword(password: String) {
        _uiState.update { it.copy(password = password, requiresPasswordPrompt = false) }
        if (pendingExtractTriggered) {
            val sel = pendingExtractSelection
            pendingExtractTriggered = false
            pendingExtractSelection = null
            extractEntries(sel)
        } else {
            openArchive(_uiState.value.archivePath, password)
        }
    }

    fun dismissPasswordPrompt() {
        pendingExtractTriggered = false
        pendingExtractSelection = null
        _uiState.update { it.copy(requiresPasswordPrompt = false) }
    }

    fun enterFolder(folderEntryPath: String) {
        _uiState.update { state ->
            state.copy(
                currentFolder = folderEntryPath,
                visibleEntries = filterFolder(state.allEntries, folderEntryPath)
            )
        }
    }

    fun navigateUpInArchive(): Boolean {
        val current = _uiState.value.currentFolder
        if (current.isEmpty()) return false
        val slash = current.lastIndexOf('/')
        val parent = if (slash >= 0) current.substring(0, slash) else ""
        enterFolder(parent)
        return true
    }

    fun extractEntries(selectedEntryPaths: Set<String>? = null) {
        val snap = _uiState.value
        val archiveFile = File(snap.archivePath)
        val parentDir = archiveFile.parentFile ?: return
        val baseFolderName = archiveFile.name
            .removeSuffix(".tar.gz")
            .substringBeforeLast('.') + "_extracted"
        val destDir = File(parentDir, baseFolderName)

        // If any targeted entry is encrypted and we don't have a password yet, prompt immediately
        val targets = if (selectedEntryPaths == null) snap.allEntries else {
            snap.allEntries.filter { entry ->
                selectedEntryPaths.any { sel -> entry.entryPath == sel || entry.entryPath.startsWith("$sel/") }
            }
        }
        if (targets.any { it.isEncrypted } && snap.password.isNullOrEmpty()) {
            pendingExtractSelection = selectedEntryPaths
            pendingExtractTriggered = true
            _uiState.update { it.copy(requiresPasswordPrompt = true) }
            return
        }

        extractJob?.cancel()
        extractJob = viewModelScope.launch {
            runCatching {
                archiveRepository.extractArchive(
                    archivePath = snap.archivePath,
                    destinationDirPath = destDir.absolutePath,
                    selectedEntryPaths = selectedEntryPaths,
                    password = snap.password
                ).collect { progress ->
                    _uiState.update {
                        it.copy(activeTransfer = if (progress.isCompleted) null else progress)
                    }
                }
            }.onSuccess {
                _uiState.update {
                    it.copy(activeTransfer = null, message = destDir.absolutePath)
                }
            }.onFailure { err ->
                val needsPwd = err is ArchivePasswordRequiredException || err is InvalidArchivePasswordException
                if (needsPwd) {
                    pendingExtractSelection = selectedEntryPaths
                    pendingExtractTriggered = true
                }
                _uiState.update {
                    it.copy(
                        activeTransfer = null,
                        requiresPasswordPrompt = needsPwd,
                        message = err.message
                    )
                }
            }
        }
    }

    fun cancelExtraction() {
        extractJob?.cancel()
        extractJob = null
        _uiState.update { it.copy(activeTransfer = null) }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }

    private fun filterFolder(entries: List<ArchiveEntryItem>, folder: String): List<ArchiveEntryItem> {
        return entries.filter { it.parentPath == folder }
    }
}
