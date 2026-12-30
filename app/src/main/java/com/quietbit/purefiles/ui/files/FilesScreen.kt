package com.quietbit.purefiles.ui.files

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quietbit.purefiles.R
import com.quietbit.purefiles.domain.model.ArchiveFormat
import com.quietbit.purefiles.domain.model.BatchRenameTemplate
import com.quietbit.purefiles.domain.model.ClipboardAction
import com.quietbit.purefiles.domain.model.CompressionLevel
import com.quietbit.purefiles.domain.model.FileCategory
import com.quietbit.purefiles.domain.model.FileItem
import com.quietbit.purefiles.domain.model.FileSortField
import com.quietbit.purefiles.domain.model.SortOrder
import com.quietbit.purefiles.domain.model.ViewMode
import com.quietbit.purefiles.domain.util.FileFormatters
import com.quietbit.purefiles.ui.components.BatchRenameDialog
import com.quietbit.purefiles.ui.components.PermissionRationaleCard
import com.quietbit.purefiles.ui.components.TransferProgressDialog
import com.quietbit.purefiles.ui.util.FileIntentHelper
import java.io.File

@Composable
fun FilesRoute(
    viewModel: FilesViewModel,
    onRequestStoragePermission: () -> Unit,
    onOpenArchive: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val proRequiredMsg = stringResource(R.string.pro_required_message)

    LaunchedEffect(state.message) {
        val msg = state.message
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeMessage()
        }
    }

    BackHandler(
        enabled = state.selectedPaths.isNotEmpty() ||
            state.activeCategory != null ||
            (state.currentPath.isNotEmpty() && state.currentPath != state.rootPath)
    ) {
        viewModel.navigateUp()
    }

    FilesScreenContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onRequestPermission = onRequestStoragePermission,
        onContinueSandbox = viewModel::continueInSandboxFolder,
        onSearchQueryChange = viewModel::setSearchQuery,
        onSelectCategory = viewModel::selectCategory,
        onNavigatePath = viewModel::navigateToDirectory,
        onItemClick = { item ->
            when {
                state.selectedPaths.isNotEmpty() -> viewModel.toggleSelection(item.path)
                item.isDirectory -> viewModel.navigateToDirectory(item.path)
                item.isArchive -> {
                    viewModel.recordFileOpened(item)
                    onOpenArchive(item.path)
                }
                else -> {
                    viewModel.recordFileOpened(item)
                    FileIntentHelper.openFile(context, item)
                }
            }
        },
        onItemLongClick = { item -> viewModel.toggleSelection(item.path) },
        onToggleFavorite = viewModel::toggleFavorite,
        onSelectAll = viewModel::selectAllVisible,
        onClearSelection = viewModel::clearSelection,
        onToggleViewMode = viewModel::toggleViewMode,
        onToggleHidden = viewModel::toggleShowHidden,
        onSortChange = viewModel::setSort,
        onCreateFolder = viewModel::createFolder,
        onRenameSingle = viewModel::renameSingleItem,
        onBatchRename = viewModel::batchRenameSelected,
        onDeleteSelected = viewModel::deleteSelected,
        onStageClipboard = viewModel::stageClipboard,
        onPasteClipboard = viewModel::pasteClipboardHere,
        onClearClipboard = viewModel::clearClipboard,
        onCompressSelected = viewModel::compressSelected,
        onShareSelected = {
            val selectedItems = state.items.filter { it.path in state.selectedPaths }
            FileIntentHelper.shareFiles(context, selectedItems)
        },
        onCancelTransfer = viewModel::cancelActiveOperation,
        onShowProMessage = {
            viewModel.consumeMessage()
        },
        proRequiredText = proRequiredMsg
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesScreenContent(
    state: FilesUiState,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onRequestPermission: () -> Unit = {},
    onContinueSandbox: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {},
    onSelectCategory: (FileCategory?) -> Unit = {},
    onNavigatePath: (String) -> Unit = {},
    onItemClick: (FileItem) -> Unit = {},
    onItemLongClick: (FileItem) -> Unit = {},
    onToggleFavorite: (FileItem) -> Unit = {},
    onSelectAll: () -> Unit = {},
    onClearSelection: () -> Unit = {},
    onToggleViewMode: () -> Unit = {},
    onToggleHidden: () -> Unit = {},
    onSortChange: (FileSortField, SortOrder) -> Unit = { _, _ -> },
    onCreateFolder: (String) -> Unit = {},
    onRenameSingle: (String, String) -> Unit = { _, _ -> },
    onBatchRename: (BatchRenameTemplate) -> Unit = {},
    onDeleteSelected: () -> Unit = {},
    onStageClipboard: (ClipboardAction) -> Unit = {},
    onPasteClipboard: () -> Unit = {},
    onClearClipboard: () -> Unit = {},
    onCompressSelected: (String, ArchiveFormat, CompressionLevel, String?) -> Unit = { _, _, _, _ -> },
    onShareSelected: () -> Unit = {},
    onCancelTransfer: () -> Unit = {},
    onShowProMessage: () -> Unit = {},
    proRequiredText: String = ""
) {
    var showSortMenu by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showRenameDialogFor by remember { mutableStateOf<FileItem?>(null) }
    var showBatchRenameDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showCompressDialog by remember { mutableStateOf(false) }
    var proAlertVisible by remember { mutableStateOf(false) }

    val inSelectionMode = state.selectedPaths.isNotEmpty()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (inSelectionMode) {
                TopAppBar(
                    title = {
                        Text(
                            pluralStringResource(
                                R.plurals.selected_count,
                                state.selectedPaths.size,
                                state.selectedPaths.size
                            )
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onClearSelection) {
                            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.action_cancel))
                        }
                    },
                    actions = {
                        if (state.selectedPaths.size == 1) {
                            val singleItem = state.items.firstOrNull { it.path in state.selectedPaths }
                            if (singleItem != null) {
                                IconButton(onClick = { showRenameDialogFor = singleItem }) {
                                    Icon(
                                        Icons.Outlined.DriveFileRenameOutline,
                                        contentDescription = stringResource(R.string.action_rename)
                                    )
                                }
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    if (state.settings.isProUnlocked) {
                                        showBatchRenameDialog = true
                                    } else {
                                        onShowProMessage()
                                        proAlertVisible = true
                                    }
                                }
                            ) {
                                Icon(
                                    Icons.Outlined.DriveFileRenameOutline,
                                    contentDescription = stringResource(R.string.action_batch_rename)
                                )
                            }
                        }
                        IconButton(onClick = onSelectAll) {
                            Icon(Icons.Outlined.SelectAll, contentDescription = stringResource(R.string.action_select_all))
                        }
                    }
                )
            } else {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            fontWeight = FontWeight.Bold
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = { showNewFolderDialog = true },
                            modifier = Modifier.testTag("new_folder_button")
                        ) {
                            Icon(
                                Icons.Outlined.CreateNewFolder,
                                contentDescription = stringResource(R.string.action_new_folder)
                            )
                        }
                        IconButton(
                            onClick = onToggleViewMode,
                            modifier = Modifier.testTag("toggle_view_mode_button")
                        ) {
                            Icon(
                                imageVector = if (state.settings.viewMode == ViewMode.LIST) {
                                    Icons.Outlined.GridView
                                } else {
                                    Icons.AutoMirrored.Outlined.ViewList
                                },
                                contentDescription = stringResource(R.string.action_view_grid)
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showSortMenu = true },
                                modifier = Modifier.testTag("sort_menu_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.Sort,
                                    contentDescription = stringResource(R.string.action_sort)
                                )
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                FileSortField.entries.forEach { field ->
                                    val label = when (field) {
                                        FileSortField.NAME -> stringResource(R.string.sort_name)
                                        FileSortField.DATE -> stringResource(R.string.sort_date)
                                        FileSortField.SIZE -> stringResource(R.string.sort_size)
                                        FileSortField.TYPE -> stringResource(R.string.sort_type)
                                    }
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            val nextOrder = if (state.settings.sortField == field &&
                                                state.settings.sortOrder == SortOrder.ASCENDING
                                            ) {
                                                SortOrder.DESCENDING
                                            } else {
                                                SortOrder.ASCENDING
                                            }
                                            onSortChange(field, nextOrder)
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        Box {
                            IconButton(onClick = { showOverflowMenu = true }) {
                                Icon(Icons.Outlined.MoreVert, contentDescription = null)
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_toggle_hidden)) },
                                    trailingIcon = {
                                        Checkbox(
                                            checked = state.settings.showHiddenFiles,
                                            onCheckedChange = null
                                        )
                                    },
                                    onClick = {
                                        onToggleHidden()
                                        showOverflowMenu = false
                                    }
                                )
                            }
                        }
                    }
                )
            }
        },
        bottomBar = {
            if (inSelectionMode) {
                BottomAppBar(
                    modifier = Modifier.testTag("selection_action_bar")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        IconButton(onClick = { onStageClipboard(ClipboardAction.COPY) }) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.action_copy))
                        }
                        IconButton(onClick = { onStageClipboard(ClipboardAction.MOVE) }) {
                            Icon(Icons.AutoMirrored.Outlined.DriveFileMove, contentDescription = stringResource(R.string.action_move))
                        }
                        IconButton(onClick = { showCompressDialog = true }) {
                            Icon(Icons.Outlined.FolderZip, contentDescription = stringResource(R.string.action_archive))
                        }
                        IconButton(onClick = onShareSelected) {
                            Icon(Icons.Outlined.Share, contentDescription = stringResource(R.string.action_share))
                        }
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        if (!state.hasStoragePermission && !state.sandboxOverride) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                PermissionRationaleCard(
                    onGrantClick = onRequestPermission,
                    onContinueSandboxClick = onContinueSandbox
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                StorageSummaryCard(state = state)

                CategoryShortcutRow(
                    activeCategory = state.activeCategory,
                    onSelectCategory = onSelectCategory
                )

                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text(stringResource(R.string.search_hint)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Outlined.Close, contentDescription = null)
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("search_input")
                )

                if (state.activeCategory == null) {
                    BreadcrumbBar(
                        rootPath = state.rootPath,
                        currentPath = state.currentPath,
                        onNavigate = onNavigatePath
                    )
                }

                if (state.clipboard != null) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.ContentPaste, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${state.clipboard.sourcePaths.size} (${state.clipboard.action.name})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Row {
                                TextButton(onClick = onClearClipboard) {
                                    Text(stringResource(R.string.action_cancel))
                                }
                                TextButton(onClick = onPasteClipboard) {
                                    Text(stringResource(R.string.action_paste_here))
                                }
                            }
                        }
                    }
                }

                when {
                    state.isLoading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    state.items.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp)
                                .testTag("empty_folder_state"),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Outlined.Folder,
                                    contentDescription = null,
                                    modifier = Modifier.size(56.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = stringResource(R.string.empty_folder_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.empty_folder_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    state.settings.viewMode == ViewMode.GRID -> {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 148.dp),
                            contentPadding = PaddingValues(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("files_grid")
                        ) {
                            items(state.items, key = { it.path }) { item ->
                                FileGridCard(
                                    item = item,
                                    isSelected = item.path in state.selectedPaths,
                                    isFavorite = item.path in state.favoritePaths,
                                    onClick = { onItemClick(item) },
                                    onLongClick = { onItemLongClick(item) },
                                    onToggleFavorite = { onToggleFavorite(item) }
                                )
                            }
                        }
                    }
                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(vertical = 4.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("files_list")
                        ) {
                            items(state.items, key = { it.path }) { item ->
                                FileListRow(
                                    item = item,
                                    isSelected = item.path in state.selectedPaths,
                                    inSelectionMode = inSelectionMode,
                                    isFavorite = item.path in state.favoritePaths,
                                    onClick = { onItemClick(item) },
                                    onLongClick = { onItemLongClick(item) },
                                    onToggleFavorite = { onToggleFavorite(item) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.activeTransfer != null) {
        TransferProgressDialog(
            progress = state.activeTransfer,
            onCancel = onCancelTransfer
        )
    }

    if (showNewFolderDialog) {
        SimpleTextInputDialog(
            title = stringResource(R.string.dialog_new_folder_title),
            label = stringResource(R.string.dialog_folder_name_label),
            initialValue = "",
            onConfirm = { name ->
                showNewFolderDialog = false
                onCreateFolder(name)
            },
            onDismiss = { showNewFolderDialog = false }
        )
    }

    showRenameDialogFor?.let { target ->
        SimpleTextInputDialog(
            title = stringResource(R.string.dialog_rename_title),
            label = stringResource(R.string.dialog_new_name_label),
            initialValue = target.name,
            onConfirm = { newName ->
                showRenameDialogFor = null
                onRenameSingle(target.path, newName)
            },
            onDismiss = { showRenameDialogFor = null }
        )
    }

    if (showBatchRenameDialog) {
        val selected = state.items.filter { it.path in state.selectedPaths }
        BatchRenameDialog(
            selectedItems = selected,
            onConfirm = { template ->
                showBatchRenameDialog = false
                onBatchRename(template)
            },
            onDismiss = { showBatchRenameDialog = false }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.dialog_delete_title)) },
            text = {
                Text(
                    pluralStringResource(
                        R.plurals.dialog_delete_message,
                        state.selectedPaths.size,
                        state.selectedPaths.size
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteSelected()
                    }
                ) {
                    Text(
                        stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showCompressDialog) {
        CreateArchiveDialog(
            isProUnlocked = state.settings.isProUnlocked,
            defaultArchiveName = state.items.firstOrNull { it.path in state.selectedPaths }
                ?.name?.substringBeforeLast('.') ?: "archive",
            onConfirm = { name, format, level, password ->
                showCompressDialog = false
                onCompressSelected(name, format, level, password)
            },
            onDismiss = { showCompressDialog = false }
        )
    }

    if (proAlertVisible && proRequiredText.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { proAlertVisible = false },
            title = { Text(stringResource(R.string.pro_card_title)) },
            text = { Text(proRequiredText) },
            confirmButton = {
                TextButton(onClick = { proAlertVisible = false }) {
                    Text(stringResource(R.string.action_confirm))
                }
            }
        )
    }
}

@Composable
private fun StorageSummaryCard(state: FilesUiState) {
    if (state.storageSummary.totalBytes <= 0L) return
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("storage_summary_card"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.storage_summary_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${(state.storageSummary.usedRatio * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { state.storageSummary.usedRatio },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(
                    R.string.storage_used_format,
                    FileFormatters.formatFileSize(state.storageSummary.usedBytes),
                    FileFormatters.formatFileSize(state.storageSummary.totalBytes),
                    FileFormatters.formatFileSize(state.storageSummary.freeBytes)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CategoryShortcutRow(
    activeCategory: FileCategory?,
    onSelectCategory: (FileCategory?) -> Unit
) {
    val categories = listOf(
        FileCategory.DOWNLOADS to stringResource(R.string.cat_downloads),
        FileCategory.IMAGES to stringResource(R.string.cat_images),
        FileCategory.VIDEOS to stringResource(R.string.cat_videos),
        FileCategory.AUDIO to stringResource(R.string.cat_audio),
        FileCategory.DOCUMENTS to stringResource(R.string.cat_documents),
        FileCategory.ARCHIVES to stringResource(R.string.cat_archives),
        FileCategory.APKS to stringResource(R.string.cat_apks),
        FileCategory.FAVORITES to stringResource(R.string.cat_favorites),
        FileCategory.RECENT to stringResource(R.string.cat_recent)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        categories.forEach { (category, title) ->
            FilterChip(
                selected = activeCategory == category,
                onClick = { onSelectCategory(category) },
                label = { Text(title) }
            )
        }
    }
}

@Composable
private fun BreadcrumbBar(
    rootPath: String,
    currentPath: String,
    onNavigate: (String) -> Unit
) {
    val segments = remember(rootPath, currentPath) {
        val list = mutableListOf<Pair<String, String>>()
        if (rootPath.isNotEmpty()) {
            list.add("Storage" to rootPath)
            if (currentPath.startsWith(rootPath) && currentPath.length > rootPath.length) {
                val rel = currentPath.removePrefix(rootPath).trim(File.separatorChar, '/')
                var acc = rootPath
                for (part in rel.split(File.separatorChar, '/').filter { it.isNotEmpty() }) {
                    acc = File(acc, part).absolutePath
                    list.add(part to acc)
                }
            }
        }
        list
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        segments.forEachIndexed { idx, (label, path) ->
            AssistChip(
                onClick = { onNavigate(path) },
                label = {
                    Text(
                        text = if (idx == 0) stringResource(R.string.root_storage) else label,
                        maxLines = 1
                    )
                }
            )
            if (idx < segments.lastIndex) {
                Text("/", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileListRow(
    item: FileItem,
    isSelected: Boolean,
    inSelectionMode: Boolean,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("file_item_${item.name}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (inSelectionMode) {
            Icon(
                imageVector = if (isSelected) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
        } else {
            Icon(
                imageVector = fileIconFor(item),
                contentDescription = null,
                tint = if (item.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(32.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (item.isDirectory) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val meta = if (item.isDirectory) {
                pluralStringResource(R.plurals.items_count, item.childCount, item.childCount) + " • " +
                    FileFormatters.formatDateTime(item.lastModified)
            } else {
                FileFormatters.formatFileSize(item.sizeBytes) + " • " +
                    FileFormatters.formatDateTime(item.lastModified)
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                contentDescription = stringResource(R.string.action_favorite),
                tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileGridCard(
    item: FileItem,
    isSelected: Boolean,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("file_item_${item.name}"),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = fileIconFor(item),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
                IconButton(onClick = onToggleFavorite, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (item.isDirectory) {
                    pluralStringResource(R.plurals.items_count, item.childCount, item.childCount)
                } else {
                    FileFormatters.formatFileSize(item.sizeBytes)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun fileIconFor(item: FileItem): ImageVector {
    if (item.isDirectory) return Icons.Outlined.Folder
    if (item.isArchive) return Icons.Outlined.FolderZip
    return when (FileFormatters.categorizeFileName(item.name)) {
        FileCategory.IMAGES -> Icons.Outlined.Image
        FileCategory.VIDEOS -> Icons.Outlined.VideoFile
        FileCategory.AUDIO -> Icons.Outlined.AudioFile
        FileCategory.APKS -> Icons.Outlined.Android
        FileCategory.RECENT -> Icons.Outlined.History
        else -> Icons.Outlined.Description
    }
}

@Composable
private fun SimpleTextInputDialog(
    title: String,
    label: String,
    initialValue: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (text.isNotBlank()) onConfirm(text.trim()) },
                enabled = text.isNotBlank()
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
private fun CreateArchiveDialog(
    isProUnlocked: Boolean,
    defaultArchiveName: String,
    onConfirm: (String, ArchiveFormat, CompressionLevel, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(defaultArchiveName) }
    var format by remember { mutableStateOf(ArchiveFormat.ZIP) }
    var level by remember { mutableStateOf(CompressionLevel.NORMAL) }
    var encryptAes by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.archive_create_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.archive_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stringResource(R.string.archive_format_label),
                    style = MaterialTheme.typography.labelMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(ArchiveFormat.ZIP, ArchiveFormat.SEVEN_Z, ArchiveFormat.TAR_GZ).forEach { fmt ->
                        FilterChip(
                            selected = format == fmt,
                            onClick = {
                                format = fmt
                                if (fmt != ArchiveFormat.ZIP) encryptAes = false
                            },
                            label = { Text(fmt.defaultExtension.uppercase()) }
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.archive_level_label),
                    style = MaterialTheme.typography.labelMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompressionLevel.entries.forEach { lv ->
                        val title = when (lv) {
                            CompressionLevel.FAST -> stringResource(R.string.archive_level_fast)
                            CompressionLevel.NORMAL -> stringResource(R.string.archive_level_normal)
                            CompressionLevel.ULTRA -> stringResource(R.string.archive_level_ultra)
                        }
                        FilterChip(
                            selected = level == lv,
                            onClick = { level = lv },
                            label = { Text(title) }
                        )
                    }
                }
                if (format == ArchiveFormat.ZIP) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = encryptAes,
                            enabled = isProUnlocked,
                            onCheckedChange = { encryptAes = it }
                        )
                        Text(
                            text = stringResource(R.string.archive_encrypt_aes),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (encryptAes && isProUnlocked) {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text(stringResource(R.string.archive_password_label)) },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val pwd = if (encryptAes && isProUnlocked) password else null
                    onConfirm(name, format, level, pwd)
                },
                enabled = name.isNotBlank() && (!encryptAes || password.isNotBlank())
            ) {
                Text(stringResource(R.string.action_archive))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
