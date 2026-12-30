package com.quietbit.purefiles.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.google.common.truth.Truth.assertThat
import com.quietbit.purefiles.domain.model.FileItem
import com.quietbit.purefiles.domain.model.LanServerState
import com.quietbit.purefiles.domain.model.StorageSummary
import com.quietbit.purefiles.domain.model.UserSettings
import com.quietbit.purefiles.ui.files.FilesScreenContent
import com.quietbit.purefiles.ui.files.FilesUiState
import com.quietbit.purefiles.ui.settings.SettingsScreenContent
import com.quietbit.purefiles.ui.settings.SettingsUiState
import com.quietbit.purefiles.ui.theme.PureFilesTheme
import com.quietbit.purefiles.ui.tools.ToolsNetworkContent
import com.quietbit.purefiles.ui.tools.ToolsUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp")
class PureFilesComposeUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `FilesScreen displays empty folder state when directory has no items`() {
        composeTestRule.setContent {
            PureFilesTheme {
                FilesScreenContent(
                    state = FilesUiState(
                        hasStoragePermission = true,
                        rootPath = "/storage/emulated/0",
                        currentPath = "/storage/emulated/0",
                        items = emptyList(),
                        storageSummary = StorageSummary(
                            totalBytes = 64L * 1024 * 1024 * 1024,
                            freeBytes = 32L * 1024 * 1024 * 1024,
                            usedBytes = 32L * 1024 * 1024 * 1024
                        )
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("empty_folder_state").assertIsDisplayed()
        composeTestRule.onNodeWithTag("storage_summary_card").assertIsDisplayed()
    }

    @Test
    fun `FilesScreen shows permission rationale when storage access is missing`() {
        var grantClicked = false
        composeTestRule.setContent {
            PureFilesTheme {
                FilesScreenContent(
                    state = FilesUiState(hasStoragePermission = false, sandboxOverride = false),
                    onRequestPermission = { grantClicked = true }
                )
            }
        }

        composeTestRule.onNodeWithTag("permission_rationale_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("grant_permission_button").performClick()
        assertThat(grantClicked).isTrue()
    }

    @Test
    fun `FilesScreen renders sorted files and selection bottom bar when items are selected`() {
        val docsFolder = FileItem(
            path = "/storage/Docs",
            name = "Documents",
            isDirectory = true,
            sizeBytes = 0L,
            lastModified = 1700000000000L,
            extension = "",
            mimeType = "inode/directory",
            isHidden = false,
            childCount = 4
        )
        val zipFile = FileItem(
            path = "/storage/backup.zip",
            name = "backup.zip",
            isDirectory = false,
            sizeBytes = 2048L,
            lastModified = 1700000000000L,
            extension = "zip",
            mimeType = "application/zip",
            isHidden = false
        )

        composeTestRule.setContent {
            PureFilesTheme {
                FilesScreenContent(
                    state = FilesUiState(
                        hasStoragePermission = true,
                        rootPath = "/storage",
                        currentPath = "/storage",
                        items = listOf(docsFolder, zipFile),
                        selectedPaths = setOf(zipFile.path)
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("file_item_Documents").assertIsDisplayed()
        composeTestRule.onNodeWithTag("file_item_backup.zip").assertIsDisplayed()
        composeTestRule.onNodeWithTag("selection_action_bar").assertIsDisplayed()
    }

    @Test
    fun `ToolsNetworkScreen displays active LAN server URL and QR code when running`() {
        var stopClicked = false
        composeTestRule.setContent {
            PureFilesTheme {
                ToolsNetworkContent(
                    state = ToolsUiState(
                        lanState = LanServerState(
                            isRunning = true,
                            ipAddress = "192.168.1.42",
                            port = 8080,
                            url = "http://192.168.1.42:8080",
                            pinCode = "1234"
                        )
                    ),
                    onStopLan = { stopClicked = true }
                )
            }
        }

        composeTestRule.onNodeWithTag("lan_server_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("http://192.168.1.42:8080", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("lan_qr_image").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("lan_toggle_button").performScrollTo().performClick()
        assertThat(stopClicked).isTrue()
    }

    @Test
    fun `SettingsScreen renders Pro unlock card switches and QuietBit Privacy Pledge`() {
        var proClicked = false
        var hiddenToggled = false

        composeTestRule.setContent {
            PureFilesTheme {
                SettingsScreenContent(
                    state = SettingsUiState(
                        settings = UserSettings(isProUnlocked = false, showHiddenFiles = false),
                        proPrice = "$4.99",
                        coffeePrice = "$2.99"
                    ),
                    onUnlockPro = { proClicked = true },
                    onHiddenToggle = { hiddenToggled = it }
                )
            }
        }

        composeTestRule.onNodeWithTag("pro_unlock_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pro_unlock_button").performScrollTo().performClick()
        assertThat(proClicked).isTrue()

        composeTestRule.onNodeWithTag("settings_lazy_list")
            .performScrollToNode(hasTestTag("setting_hidden_switch"))
        composeTestRule.onNodeWithTag("setting_hidden_switch").performScrollTo().performClick()
        assertThat(hiddenToggled).isTrue()

        composeTestRule.onNodeWithTag("settings_lazy_list")
            .performScrollToNode(hasTestTag("privacy_pledge_card"))
        composeTestRule.onNodeWithTag("privacy_pledge_card").performScrollTo().assertIsDisplayed()
    }
}
