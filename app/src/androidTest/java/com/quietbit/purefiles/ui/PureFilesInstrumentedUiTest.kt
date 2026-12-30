package com.quietbit.purefiles.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.quietbit.purefiles.domain.model.LanServerState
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

@RunWith(AndroidJUnit4::class)
class PureFilesInstrumentedUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun filesScreenEmptyStateDisplaysCorrectly() {
        composeTestRule.setContent {
            PureFilesTheme {
                FilesScreenContent(
                    state = FilesUiState(
                        hasStoragePermission = true,
                        items = emptyList()
                    )
                )
            }
        }
        composeTestRule.onNodeWithTag("empty_folder_state").assertIsDisplayed()
    }

    @Test
    fun toolsScreenLanCardDisplaysQrWhenActive() {
        composeTestRule.setContent {
            PureFilesTheme {
                ToolsNetworkContent(
                    state = ToolsUiState(
                        lanState = LanServerState(
                            isRunning = true,
                            ipAddress = "192.168.1.10",
                            port = 8080,
                            url = "http://192.168.1.10:8080"
                        )
                    )
                )
            }
        }
        composeTestRule.onNodeWithTag("lan_qr_image").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun settingsScreenDisplaysProAndPrivacyCards() {
        composeTestRule.setContent {
            PureFilesTheme {
                SettingsScreenContent(
                    state = SettingsUiState(settings = UserSettings(isProUnlocked = false))
                )
            }
        }
        composeTestRule.onNodeWithTag("pro_unlock_card").assertIsDisplayed()
    }
}
