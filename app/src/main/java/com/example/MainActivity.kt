package com.example

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.model.ViewerFileItem
import com.example.ui.MainViewModel
import com.example.ui.components.FloatingGlassBottomNav
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LocalBackdropHazeState
import com.example.ui.components.LocalContentHazeState
import com.example.ui.components.TopLevelTab
import com.example.ui.screens.FileBrowserScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.PdfViewerScreen
import com.example.ui.screens.RecentFilesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.UnsupportedFileScreen
import com.example.ui.theme.UniversalViewerTheme
import dev.chrisbanes.haze.HazeState

object AppRoutes {
    const val HOME = "home"
    const val BROWSE = "browse"
    const val RECENT = "recent"
    const val SETTINGS = "settings"
    const val PDF_VIEWER = "pdf_viewer/{fileId}"
    const val UNSUPPORTED_VIEWER = "unsupported/{fileId}"

    fun pdfRoute(fileId: String) = "pdf_viewer/${Uri.encode(fileId)}"
    fun unsupportedRoute(fileId: String) = "unsupported/${Uri.encode(fileId)}"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            UniversalViewerApp()
        }
    }
}

@Composable
fun UniversalViewerApp(
    viewModel: MainViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val backdropHazeState = remember { HazeState() }
    val contentHazeState = remember { HazeState() }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openFileInViewer(file: ViewerFileItem) {
        viewModel.markFileViewed(file.id)
        val route = if (file.isPdf) {
            AppRoutes.pdfRoute(file.id)
        } else {
            AppRoutes.unsupportedRoute(file.id)
        }
        navController.navigate(route)
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            val imported = viewModel.importSafDocument(uri)
            openFileInViewer(imported)
        }
    }

    val openPdfOnlyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            val imported = viewModel.importSafDocument(uri)
            openFileInViewer(imported)
        }
    }

    val openFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            viewModel.importSafFolder(treeUri)
        }
    }

    val activeTab = TopLevelTab.entries.firstOrNull { it.route == currentRoute }

    UniversalViewerTheme(
        themeMode = uiState.preferences.themeMode,
        accentPreset = uiState.preferences.accentPreset,
        surfaceMaterial = uiState.preferences.surfaceMaterial,
    ) {
        CompositionLocalProvider(
            LocalBackdropHazeState provides backdropHazeState,
            LocalContentHazeState provides contentHazeState,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Ambient Liquid Glass Haze Backdrop Source (layer 0)
                LiquidGlassBackdrop(hazeState = backdropHazeState)

                NavHost(
                    navController = navController,
                    startDestination = AppRoutes.HOME,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    composable(AppRoutes.HOME) {
                        HomeDashboardScreen(
                            uiState = uiState,
                            categoryCountProvider = viewModel::categoryCount,
                            onToggleTheme = viewModel::toggleQuickTheme,
                            onOpenSystemPicker = { openDocumentLauncher.launch(arrayOf("*/*")) },
                            onSearchQueryChange = viewModel::updateHomeSearch,
                            onBrowseClick = { navigateTopLevel(AppRoutes.BROWSE) },
                            onCategoryClick = { category ->
                                viewModel.openCategoryInBrowser(category)
                                navigateTopLevel(AppRoutes.BROWSE)
                            },
                            onAllRecentClick = { navigateTopLevel(AppRoutes.RECENT) },
                            onOpenFile = ::openFileInViewer,
                        )
                    }

                    composable(AppRoutes.BROWSE) {
                        FileBrowserScreen(
                            uiState = uiState,
                            onSelectVolume = viewModel::selectVolume,
                            onUpdateFilter = viewModel::updateBrowserFilter,
                            onSetSort = viewModel::setSortOption,
                            onToggleViewMode = viewModel::toggleBrowserViewMode,
                            onOpenFolder = viewModel::openFolder,
                            onNavigateUpFolder = viewModel::navigateUpFolder,
                            onClearCategoryFilter = viewModel::clearCategoryFilter,
                            onOpenSafFolderPicker = { openFolderLauncher.launch(null) },
                            onOpenSafFilePicker = { openDocumentLauncher.launch(arrayOf("*/*")) },
                            onOpenFile = ::openFileInViewer,
                        )
                    }

                    composable(AppRoutes.RECENT) {
                        RecentFilesScreen(
                            uiState = uiState,
                            onSelectFilter = viewModel::setRecentFilter,
                            onTogglePin = viewModel::togglePin,
                            onOpenFile = ::openFileInViewer,
                        )
                    }

                    composable(AppRoutes.SETTINGS) {
                        SettingsScreen(
                            uiState = uiState,
                            onSelectThemeMode = viewModel::setThemeMode,
                            onSelectAccentPreset = viewModel::setAccentPreset,
                            onSelectSurfaceMaterial = viewModel::setSurfaceMaterial,
                            onToggleHardwareDecode = viewModel::setHardwareDecode,
                            onClearCache = viewModel::clearPreviewCache,
                        )
                    }

                    composable(
                        route = AppRoutes.PDF_VIEWER,
                        arguments = listOf(navArgument("fileId") { type = NavType.StringType }),
                    ) { entry ->
                        val fileId = Uri.decode(entry.arguments?.getString("fileId").orEmpty())
                        val file = uiState.files.firstOrNull { it.id == fileId } ?: uiState.files.first()
                        PdfViewerScreen(
                            file = file,
                            onBack = { navController.popBackStack() },
                            onPageChanged = { page, total ->
                                viewModel.updatePdfLastPage(file.id, page, total)
                            },
                        )
                    }

                    composable(
                        route = AppRoutes.UNSUPPORTED_VIEWER,
                        arguments = listOf(navArgument("fileId") { type = NavType.StringType }),
                    ) { entry ->
                        val fileId = Uri.decode(entry.arguments?.getString("fileId").orEmpty())
                        val file = uiState.files.firstOrNull { it.id == fileId } ?: uiState.files.first()
                        UnsupportedFileScreen(
                            file = file,
                            onBack = { navController.popBackStack() },
                            onPickPdf = { openPdfOnlyLauncher.launch(arrayOf("application/pdf")) },
                        )
                    }
                }

                if (activeTab != null) {
                    FloatingGlassBottomNav(
                        currentTab = activeTab,
                        hazeState = contentHazeState,
                        onSelectTab = { tab -> navigateTopLevel(tab.route) },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
    }
}
