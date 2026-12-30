package com.quietbit.purefiles.ui.tools

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quietbit.purefiles.R
import com.quietbit.purefiles.data.network.QrCodeGenerator
import com.quietbit.purefiles.domain.model.NetworkProfile
import com.quietbit.purefiles.domain.model.RemoteFileItem
import com.quietbit.purefiles.domain.model.RemoteProtocol
import com.quietbit.purefiles.domain.util.FileFormatters

@Composable
fun ToolsNetworkRoute(
    viewModel: ToolsViewModel,
    onOpenStorageAnalyzer: () -> Unit,
    onNavigateToFilesTab: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        val msg = state.message
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeMessage()
        }
    }

    ToolsNetworkContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onStartLan = viewModel::startLanServer,
        onStopLan = viewModel::stopLanServer,
        onOpenAnalyzer = onOpenStorageAnalyzer,
        onNavigateToFiles = onNavigateToFilesTab,
        onSaveProfile = viewModel::saveRemoteProfile,
        onDeleteProfile = viewModel::deleteRemoteProfile,
        onBrowseProfile = { profile, path -> viewModel.browseRemoteProfile(profile, path) },
        onDownloadRemote = viewModel::downloadRemoteItem,
        onCloseRemoteBrowser = viewModel::closeRemoteBrowser
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsNetworkContent(
    state: ToolsUiState,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onStartLan: (String?) -> Unit = {},
    onStopLan: () -> Unit = {},
    onOpenAnalyzer: () -> Unit = {},
    onNavigateToFiles: () -> Unit = {},
    onSaveProfile: (NetworkProfile) -> Unit = {},
    onDeleteProfile: (Long) -> Unit = {},
    onBrowseProfile: (NetworkProfile, String) -> Unit = { _, _ -> },
    onDownloadRemote: (NetworkProfile, RemoteFileItem) -> Unit = { _, _ -> },
    onCloseRemoteBrowser: () -> Unit = {}
) {
    var pinInput by remember { mutableStateOf("") }
    var showAddRemoteDialog by remember { mutableStateOf(false) }
    var showProRequiredDialog by remember { mutableStateOf(false) }

    val qrBitmap = remember(state.lanState.isRunning, state.lanState.url, state.lanState.pinCode) {
        if (state.lanState.isRunning && state.lanState.url.isNotBlank()) {
            val qrUrl = if (!state.lanState.pinCode.isNullOrBlank()) {
                "${state.lanState.url}/?pin=${state.lanState.pinCode}"
            } else {
                state.lanState.url
            }
            QrCodeGenerator.generateQrBitmap(qrUrl, sizePx = 420)
        } else {
            null
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.nav_tools),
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
                .testTag("tools_lazy_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Local Wi-Fi HTTP Drop Server Card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lan_server_card"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Outlined.WifiTethering,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.tools_lan_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = stringResource(R.string.tools_lan_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (!state.lanState.isRunning) {
                            OutlinedTextField(
                                value = pinInput,
                                onValueChange = { pinInput = it.filter { c -> c.isDigit() }.take(8) },
                                label = { Text(stringResource(R.string.tools_lan_pin_label)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("lan_pin_input")
                            )
                            Button(
                                onClick = { onStartLan(pinInput.takeIf { it.length >= 4 }) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("lan_toggle_button")
                            ) {
                                Text(stringResource(R.string.tools_lan_start))
                            }
                        } else {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.tools_lan_running_at, state.lanState.url),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (!state.lanState.pinCode.isNullOrBlank()) {
                                        Text(
                                            text = stringResource(R.string.tools_lan_pin_active, state.lanState.pinCode),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                    if (qrBitmap != null) {
                                        Image(
                                            bitmap = qrBitmap.asImageBitmap(),
                                            contentDescription = "Wi-Fi QR Code",
                                            modifier = Modifier
                                                .size(180.dp)
                                                .testTag("lan_qr_image")
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.tools_lan_scan_qr),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (state.lanState.recentTransfers.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    state.lanState.recentTransfers.take(5).forEach { log ->
                                        Text(
                                            text = log,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }

                            Button(
                                onClick = onStopLan,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("lan_toggle_button")
                            ) {
                                Text(stringResource(R.string.tools_lan_stop))
                            }
                        }
                    }
                }
            }

            // 2. Storage Analyzer Card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("storage_analyzer_card"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Outlined.PieChart,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.tools_analyzer_card_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = stringResource(R.string.tools_analyzer_card_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onOpenAnalyzer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("open_analyzer_button")
                        ) {
                            Text(stringResource(R.string.tools_analyzer_open))
                        }
                    }
                }
            }

            // 3. Batch Rename Card (Pro)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Outlined.DriveFileRenameOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.tools_batch_rename_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = stringResource(R.string.tools_batch_rename_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                if (state.settings.isProUnlocked) onNavigateToFiles()
                                else showProRequiredDialog = true
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.action_batch_rename))
                        }
                    }
                }
            }

            // 4. Remote SMB / WebDAV Connections Card (Pro)
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("remote_profiles_card"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Outlined.Dns,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.tools_remote_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            AssistChip(
                                onClick = {
                                    if (state.settings.isProUnlocked) showAddRemoteDialog = true
                                    else showProRequiredDialog = true
                                },
                                leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                                label = { Text(stringResource(R.string.tools_remote_add)) },
                                modifier = Modifier.testTag("add_remote_profile_button")
                            )
                        }
                        Text(
                            text = stringResource(R.string.tools_remote_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (state.profiles.isEmpty()) {
                            Text(
                                text = stringResource(R.string.tools_remote_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            state.profiles.forEach { profile ->
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (state.settings.isProUnlocked) {
                                                    onBrowseProfile(profile, "")
                                                } else {
                                                    showProRequiredDialog = true
                                                }
                                            }
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = profile.displayName,
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "${profile.protocol.name} • ${profile.host}:${profile.port}/${profile.shareOrBasePath}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { onDeleteProfile(profile.id) }) {
                                            Icon(
                                                Icons.Outlined.Delete,
                                                contentDescription = stringResource(R.string.action_delete)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddRemoteDialog) {
        AddNetworkProfileDialog(
            onSave = { profile ->
                showAddRemoteDialog = false
                onSaveProfile(profile)
            },
            onDismiss = { showAddRemoteDialog = false }
        )
    }

    state.remoteBrowser?.let { browser ->
        RemoteBrowserDialog(
            browser = browser,
            onNavigateFolder = { relPath -> onBrowseProfile(browser.profile, relPath) },
            onDownloadFile = { item -> onDownloadRemote(browser.profile, item) },
            onDismiss = onCloseRemoteBrowser
        )
    }

    if (showProRequiredDialog) {
        AlertDialog(
            onDismissRequest = { showProRequiredDialog = false },
            title = { Text(stringResource(R.string.pro_card_title)) },
            text = { Text(stringResource(R.string.pro_required_message)) },
            confirmButton = {
                TextButton(onClick = { showProRequiredDialog = false }) {
                    Text(stringResource(R.string.action_confirm))
                }
            }
        )
    }
}

@Composable
private fun AddNetworkProfileDialog(
    onSave: (NetworkProfile) -> Unit,
    onDismiss: () -> Unit
) {
    var displayName by remember { mutableStateOf("") }
    var protocol by remember { mutableStateOf(RemoteProtocol.SMB) }
    var host by remember { mutableStateOf("") }
    var portText by remember { mutableStateOf(RemoteProtocol.SMB.defaultPort.toString()) }
    var sharePath by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tools_remote_add)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RemoteProtocol.entries.forEach { proto ->
                        FilterChip(
                            selected = protocol == proto,
                            onClick = {
                                protocol = proto
                                portText = proto.defaultPort.toString()
                            },
                            label = { Text(proto.name) }
                        )
                    }
                }
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text(stringResource(R.string.remote_display_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text(stringResource(R.string.remote_host)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.filter { c -> c.isDigit() } },
                    label = { Text(stringResource(R.string.remote_port)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sharePath,
                    onValueChange = { sharePath = it },
                    label = { Text(stringResource(R.string.remote_share_path)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(stringResource(R.string.remote_username)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.remote_password)) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = displayName.isNotBlank() && host.isNotBlank(),
                onClick = {
                    onSave(
                        NetworkProfile(
                            displayName = displayName.trim(),
                            protocol = protocol,
                            host = host.trim(),
                            port = portText.toIntOrNull() ?: protocol.defaultPort,
                            shareOrBasePath = sharePath.trim(),
                            username = username.trim(),
                            password = password
                        )
                    )
                }
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun RemoteBrowserDialog(
    browser: RemoteBrowserState,
    onNavigateFolder: (String) -> Unit,
    onDownloadFile: (RemoteFileItem) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(browser.profile.displayName)
                Text(
                    text = "/${browser.currentRelativePath}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            if (browser.isLoading) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(modifier = Modifier.height(320.dp)) {
                    if (browser.currentRelativePath.isNotEmpty()) {
                        item {
                            val parent = browser.currentRelativePath.substringBeforeLast('/', "")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigateFolder(parent) }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Outlined.Folder, contentDescription = null)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("..")
                            }
                        }
                    }
                    items(browser.items, key = { it.remotePath }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (item.isDirectory) onNavigateFolder(item.remotePath)
                                    else onDownloadFile(item)
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, fontWeight = if (item.isDirectory) FontWeight.SemiBold else FontWeight.Normal)
                                if (!item.isDirectory) {
                                    Text(
                                        FileFormatters.formatFileSize(item.sizeBytes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (!item.isDirectory) {
                                IconButton(onClick = { onDownloadFile(item) }) {
                                    Icon(Icons.Outlined.Download, contentDescription = null)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
