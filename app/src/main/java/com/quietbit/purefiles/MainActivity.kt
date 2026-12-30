package com.quietbit.purefiles

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quietbit.purefiles.domain.model.UserSettings
import com.quietbit.purefiles.domain.repository.SettingsRepository
import com.quietbit.purefiles.ui.files.FilesViewModel
import com.quietbit.purefiles.ui.navigation.PureFilesNavHost
import com.quietbit.purefiles.ui.theme.PureFilesTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject
    lateinit var settingsRepository: SettingsRepository

    private val filesViewModel: FilesViewModel by viewModels()

    private val allFilesAccessLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        filesViewModel.refreshPermissionAndLoad()
    }

    private val legacyPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        filesViewModel.refreshPermissionAndLoad()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val userSettings by settingsRepository.settingsFlow.collectAsStateWithLifecycle(
                initialValue = UserSettings()
            )
            PureFilesTheme(
                themeMode = userSettings.themeMode,
                isProUnlocked = userSettings.isProUnlocked
            ) {
                PureFilesNavHost(
                    filesViewModel = filesViewModel,
                    onRequestStoragePermission = ::requestStorageAccess
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        filesViewModel.refreshPermissionAndLoad()
    }

    private fun requestStorageAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val appIntent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:$packageName")
            )
            val fallbackIntent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
            runCatching { allFilesAccessLauncher.launch(appIntent) }
                .onFailure { allFilesAccessLauncher.launch(fallbackIntent) }
        } else {
            legacyPermissionsLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            )
        }
    }
}
