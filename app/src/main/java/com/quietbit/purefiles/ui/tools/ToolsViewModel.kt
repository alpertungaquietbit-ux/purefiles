package com.quietbit.purefiles.ui.tools

import android.os.Environment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.quietbit.purefiles.domain.model.LanServerState
import com.quietbit.purefiles.domain.model.NetworkProfile
import com.quietbit.purefiles.domain.model.RemoteFileItem
import com.quietbit.purefiles.domain.model.StorageAnalysisResult
import com.quietbit.purefiles.domain.model.UserSettings
import com.quietbit.purefiles.domain.repository.FileRepository
import com.quietbit.purefiles.domain.repository.LanServerRepository
import com.quietbit.purefiles.domain.repository.RemoteShareRepository
import com.quietbit.purefiles.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class RemoteBrowserState(
    val profile: NetworkProfile,
    val currentRelativePath: String = "",
    val items: List<RemoteFileItem> = emptyList(),
    val isLoading: Boolean = false
)

data class ToolsUiState(
    val lanState: LanServerState = LanServerState(),
    val profiles: List<NetworkProfile> = emptyList(),
    val settings: UserSettings = UserSettings(),
    val storageAnalysis: StorageAnalysisResult? = null,
    val isAnalyzing: Boolean = false,
    val remoteBrowser: RemoteBrowserState? = null,
    val message: String? = null
)

@HiltViewModel
class ToolsViewModel @Inject constructor(
    private val fileRepository: FileRepository,
    private val lanServerRepository: LanServerRepository,
    private val remoteShareRepository: RemoteShareRepository,
    settingsRepository: SettingsRepository
) : ViewModel() {

    private data class InternalToolsState(
        val storageAnalysis: StorageAnalysisResult? = null,
        val isAnalyzing: Boolean = false,
        val remoteBrowser: RemoteBrowserState? = null,
        val message: String? = null
    )

    private val internal = MutableStateFlow(InternalToolsState())

    val uiState: StateFlow<ToolsUiState> = combine(
        lanServerRepository.serverState,
        remoteShareRepository.observeProfiles(),
        settingsRepository.settingsFlow,
        internal
    ) { lan, profiles, settings, local ->
        ToolsUiState(
            lanState = lan,
            profiles = profiles,
            settings = settings,
            storageAnalysis = local.storageAnalysis,
            isAnalyzing = local.isAnalyzing,
            remoteBrowser = local.remoteBrowser,
            message = local.message
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ToolsUiState())

    fun startLanServer(pinCode: String?) {
        viewModelScope.launch {
            val rootPath = fileRepository.getDefaultRootDirectory().absolutePath
            lanServerRepository.startServer(rootPath, port = 8080, pinCode = pinCode)
                .onFailure { err ->
                    internal.update { it.copy(message = err.message) }
                }
        }
    }

    fun stopLanServer() {
        viewModelScope.launch {
            lanServerRepository.stopServer()
        }
    }

    fun runStorageAnalysis() {
        viewModelScope.launch {
            internal.update { it.copy(isAnalyzing = true) }
            val root = fileRepository.getDefaultRootDirectory().absolutePath
            fileRepository.analyzeStorage(root).fold(
                onSuccess = { analysis ->
                    internal.update { it.copy(storageAnalysis = analysis, isAnalyzing = false) }
                },
                onFailure = { err ->
                    internal.update { it.copy(isAnalyzing = false, message = err.message) }
                }
            )
        }
    }

    fun cleanEmptyFolders() {
        val folders = internal.value.storageAnalysis?.emptyFolders?.map { it.path } ?: return
        if (folders.isEmpty()) return
        viewModelScope.launch {
            fileRepository.cleanEmptyFolders(folders).fold(
                onSuccess = { runStorageAnalysis() },
                onFailure = { err -> internal.update { it.copy(message = err.message) } }
            )
        }
    }

    fun saveRemoteProfile(profile: NetworkProfile) {
        viewModelScope.launch {
            remoteShareRepository.saveProfile(profile)
        }
    }

    fun deleteRemoteProfile(id: Long) {
        viewModelScope.launch {
            remoteShareRepository.deleteProfile(id)
        }
    }

    fun browseRemoteProfile(profile: NetworkProfile, relativePath: String = "") {
        internal.update {
            it.copy(
                remoteBrowser = RemoteBrowserState(
                    profile = profile,
                    currentRelativePath = relativePath,
                    isLoading = true
                )
            )
        }
        viewModelScope.launch {
            remoteShareRepository.listRemoteDirectory(profile, relativePath).fold(
                onSuccess = { items ->
                    internal.update {
                        it.copy(
                            remoteBrowser = RemoteBrowserState(
                                profile = profile,
                                currentRelativePath = relativePath,
                                items = items,
                                isLoading = false
                            )
                        )
                    }
                },
                onFailure = { err ->
                    internal.update {
                        it.copy(
                            remoteBrowser = it.remoteBrowser?.copy(isLoading = false),
                            message = err.message
                        )
                    }
                }
            )
        }
    }

    fun downloadRemoteItem(profile: NetworkProfile, item: RemoteFileItem) {
        viewModelScope.launch {
            val root = fileRepository.getDefaultRootDirectory()
            val downloadDir = File(root, Environment.DIRECTORY_DOWNLOADS).apply { mkdirs() }
            remoteShareRepository.downloadRemoteFile(profile, item.remotePath, downloadDir).fold(
                onSuccess = { saved ->
                    internal.update { it.copy(message = saved.absolutePath) }
                },
                onFailure = { err ->
                    internal.update { it.copy(message = err.message) }
                }
            )
        }
    }

    fun closeRemoteBrowser() {
        internal.update { it.copy(remoteBrowser = null) }
    }

    fun consumeMessage() {
        internal.update { it.copy(message = null) }
    }
}
