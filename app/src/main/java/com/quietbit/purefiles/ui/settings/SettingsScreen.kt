package com.quietbit.purefiles.ui.settings

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quietbit.purefiles.R
import com.quietbit.purefiles.domain.model.AppLanguage
import com.quietbit.purefiles.domain.model.AppThemeMode
import com.quietbit.purefiles.domain.model.ViewMode

@Composable
fun SettingsRoute(viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        val msg = state.message
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeMessage()
        }
    }

    SettingsScreenContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onThemeChange = viewModel::setThemeMode,
        onLanguageChange = viewModel::setLanguage,
        onGridToggle = viewModel::setDefaultGridView,
        onHiddenToggle = viewModel::setShowHiddenFiles,
        onMidnightIconToggle = viewModel::setMidnightIcon,
        onUnlockPro = { viewModel.purchasePro(activity) },
        onRestorePurchases = viewModel::restorePurchases,
        onTipCoffee = { viewModel.purchaseCoffee(activity) }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreenContent(
    state: SettingsUiState,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onThemeChange: (AppThemeMode) -> Unit = {},
    onLanguageChange: (AppLanguage) -> Unit = {},
    onGridToggle: (Boolean) -> Unit = {},
    onHiddenToggle: (Boolean) -> Unit = {},
    onMidnightIconToggle: (Boolean) -> Unit = {},
    onUnlockPro: () -> Unit = {},
    onRestorePurchases: () -> Unit = {},
    onTipCoffee: () -> Unit = {}
) {
    val settings = state.settings

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.nav_settings),
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("settings_lazy_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Pro One-Time Unlock Card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pro_unlock_card"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Outlined.WorkspacePremium,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (settings.isProUnlocked) {
                                    stringResource(R.string.pro_card_unlocked)
                                } else {
                                    stringResource(R.string.pro_card_title)
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Text(
                            text = stringResource(R.string.pro_card_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (!settings.isProUnlocked) {
                            Button(
                                onClick = onUnlockPro,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pro_unlock_button")
                            ) {
                                Text(stringResource(R.string.pro_unlock_button, state.proPrice))
                            }
                            TextButton(
                                onClick = onRestorePurchases,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.pro_restore_button))
                            }
                        }
                        OutlinedButton(
                            onClick = onTipCoffee,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.pro_tip_button, state.coffeePrice))
                        }
                    }
                }
            }

            // 2. Appearance & Behavior
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_appearance),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            text = stringResource(R.string.settings_theme),
                            style = MaterialTheme.typography.labelLarge
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val themeOptions = listOf(
                                AppThemeMode.SYSTEM to stringResource(R.string.theme_system),
                                AppThemeMode.LIGHT to stringResource(R.string.theme_light),
                                AppThemeMode.DARK to stringResource(R.string.theme_dark),
                                AppThemeMode.OLED to stringResource(R.string.theme_oled)
                            )
                            themeOptions.forEach { (mode, title) ->
                                val enabled = mode != AppThemeMode.OLED || settings.isProUnlocked
                                FilterChip(
                                    selected = settings.themeMode == mode,
                                    enabled = enabled,
                                    onClick = { onThemeChange(mode) },
                                    label = { Text(title) }
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.settings_language),
                            style = MaterialTheme.typography.labelLarge
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val langs = listOf(
                                AppLanguage.SYSTEM to stringResource(R.string.lang_system),
                                AppLanguage.TR to stringResource(R.string.lang_tr),
                                AppLanguage.EN to stringResource(R.string.lang_en)
                            )
                            langs.forEach { (lang, label) ->
                                FilterChip(
                                    selected = settings.language == lang,
                                    onClick = { onLanguageChange(lang) },
                                    label = { Text(label) }
                                )
                            }
                        }

                        SettingSwitchRow(
                            title = stringResource(R.string.settings_default_grid),
                            checked = settings.viewMode == ViewMode.GRID,
                            onCheckedChange = onGridToggle,
                            switchTag = "setting_grid_switch"
                        )

                        SettingSwitchRow(
                            title = stringResource(R.string.settings_show_hidden),
                            checked = settings.showHiddenFiles,
                            onCheckedChange = onHiddenToggle,
                            switchTag = "setting_hidden_switch"
                        )

                        SettingSwitchRow(
                            title = stringResource(R.string.settings_alt_icon),
                            checked = settings.useMidnightIcon,
                            enabled = settings.isProUnlocked,
                            onCheckedChange = onMidnightIconToggle,
                            switchTag = "setting_midnight_icon_switch"
                        )
                    }
                }
            }

            // 3. QuietBit Privacy Pledge Card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("privacy_pledge_card"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.privacy_pledge_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = stringResource(R.string.privacy_pledge_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${stringResource(R.string.app_name)} v1.0.0 • ${stringResource(R.string.studio_name)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTag: String,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(switchTag)
        )
    }
}
