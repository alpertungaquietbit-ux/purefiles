package com.quietbit.purefiles.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.quietbit.purefiles.R
import com.quietbit.purefiles.ui.archive.ArchiveViewModel
import com.quietbit.purefiles.ui.archive.ArchiveViewerScreen
import com.quietbit.purefiles.ui.files.FilesRoute
import com.quietbit.purefiles.ui.files.FilesViewModel
import com.quietbit.purefiles.ui.settings.SettingsRoute
import com.quietbit.purefiles.ui.settings.SettingsViewModel
import com.quietbit.purefiles.ui.tools.StorageAnalyzerScreen
import com.quietbit.purefiles.ui.tools.ToolsNetworkRoute
import com.quietbit.purefiles.ui.tools.ToolsViewModel

object PureFilesDestinations {
    const val FILES = "files"
    const val TOOLS = "tools"
    const val SETTINGS = "settings"
    const val STORAGE_ANALYZER = "storage_analyzer"
    const val ARCHIVE_VIEWER = "archive_viewer?path={path}"

    fun archiveViewerRoute(path: String): String =
        "archive_viewer?path=${Uri.encode(path)}"
}

@Composable
fun PureFilesNavHost(
    filesViewModel: FilesViewModel,
    onRequestStoragePermission: () -> Unit
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val topLevelRoutes = setOf(
        PureFilesDestinations.FILES,
        PureFilesDestinations.TOOLS,
        PureFilesDestinations.SETTINGS
    )
    val showBottomBar = currentDestination?.route in topLevelRoutes

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    val tabs = listOf(
                        Triple(PureFilesDestinations.FILES, R.string.nav_files, Icons.Outlined.Folder),
                        Triple(PureFilesDestinations.TOOLS, R.string.nav_tools, Icons.Outlined.Handyman),
                        Triple(PureFilesDestinations.SETTINGS, R.string.nav_settings, Icons.Outlined.Settings)
                    )
                    tabs.forEach { (route, labelRes, icon) ->
                        val selected = currentDestination?.hierarchy?.any { it.route == route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(icon, contentDescription = stringResource(labelRes)) },
                            label = { Text(stringResource(labelRes)) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = PureFilesDestinations.FILES,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(PureFilesDestinations.FILES) {
                FilesRoute(
                    viewModel = filesViewModel,
                    onRequestStoragePermission = onRequestStoragePermission,
                    onOpenArchive = { path ->
                        navController.navigate(PureFilesDestinations.archiveViewerRoute(path))
                    }
                )
            }

            composable(PureFilesDestinations.TOOLS) {
                val toolsViewModel: ToolsViewModel = hiltViewModel()
                ToolsNetworkRoute(
                    viewModel = toolsViewModel,
                    onOpenStorageAnalyzer = {
                        navController.navigate(PureFilesDestinations.STORAGE_ANALYZER)
                    },
                    onNavigateToFilesTab = {
                        navController.navigate(PureFilesDestinations.FILES) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }

            composable(PureFilesDestinations.STORAGE_ANALYZER) {
                val toolsViewModel: ToolsViewModel = hiltViewModel()
                StorageAnalyzerScreen(
                    viewModel = toolsViewModel,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(PureFilesDestinations.SETTINGS) {
                val settingsViewModel: SettingsViewModel = hiltViewModel()
                SettingsRoute(viewModel = settingsViewModel)
            }

            composable(
                route = PureFilesDestinations.ARCHIVE_VIEWER,
                arguments = listOf(
                    navArgument("path") {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                )
            ) { entry ->
                val archivePath = Uri.decode(entry.arguments?.getString("path").orEmpty())
                val archiveViewModel: ArchiveViewModel = hiltViewModel()
                ArchiveViewerScreen(
                    archivePath = archivePath,
                    viewModel = archiveViewModel,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
        }
    }
}
