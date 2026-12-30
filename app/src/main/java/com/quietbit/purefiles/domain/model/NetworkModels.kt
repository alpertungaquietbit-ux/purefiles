package com.quietbit.purefiles.domain.model

enum class RemoteProtocol(val defaultPort: Int) {
    SMB(445),
    WEBDAV(8080)
}

data class NetworkProfile(
    val id: Long = 0L,
    val displayName: String,
    val protocol: RemoteProtocol,
    val host: String,
    val port: Int = protocol.defaultPort,
    val shareOrBasePath: String = "",
    val username: String = "",
    val password: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class RemoteFileItem(
    val remotePath: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long
)

data class LanServerState(
    val isRunning: Boolean = false,
    val ipAddress: String = "",
    val port: Int = 8080,
    val url: String = "",
    val pinCode: String? = null,
    val sharedRootPath: String = "",
    val recentTransfers: List<String> = emptyList()
)

data class UserSettings(
    val viewMode: ViewMode = ViewMode.LIST,
    val sortField: FileSortField = FileSortField.NAME,
    val sortOrder: SortOrder = SortOrder.ASCENDING,
    val showHiddenFiles: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val useMidnightIcon: Boolean = false,
    val isProUnlocked: Boolean = false
)
