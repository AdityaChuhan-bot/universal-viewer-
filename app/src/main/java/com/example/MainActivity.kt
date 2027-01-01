package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.SemVerComparator
import com.example.model.ViewerFileItem
import com.example.model.ViewerKind
import com.example.ui.MainViewModel
import com.example.ui.components.FloatingGlassBottomNav
import com.example.ui.components.GlassCard
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LocalBackdropHazeState
import com.example.ui.components.LocalContentHazeState
import com.example.ui.components.TopLevelTab
import com.example.ui.screens.DocxViewerScreen
import com.example.ui.screens.EpubViewerScreen
import com.example.ui.screens.FileBrowserScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.ImageViewerScreen
import com.example.ui.screens.PdfViewerScreen
import com.example.ui.screens.PptxViewerScreen
import com.example.ui.screens.RecentFilesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SpreadsheetViewerScreen
import com.example.ui.screens.TextViewerScreen
import com.example.ui.screens.UnsupportedFileScreen
import com.example.ui.screens.VideoViewerScreen
import com.example.ui.theme.MonoSmallStyle
import com.example.ui.theme.UniversalViewerTheme
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

object AppRoutes {
    const val HOME = "home"
    const val BROWSE = "browse"
    const val RECENT = "recent"
    const val SETTINGS = "settings"
    const val PDF_VIEWER = "pdf_viewer/{fileId}"
    const val DOCX_VIEWER = "docx_viewer/{fileId}"
    const val PPTX_VIEWER = "pptx_viewer/{fileId}"
    const val SHEET_VIEWER = "sheet_viewer/{fileId}"
    const val IMAGE_VIEWER = "image_viewer/{fileId}"
    const val VIDEO_VIEWER = "video_viewer/{fileId}"
    const val TEXT_VIEWER = "text_viewer/{fileId}"
    const val EPUB_VIEWER = "epub_viewer/{fileId}"
    const val UNSUPPORTED_VIEWER = "unsupported/{fileId}"

    fun routeForFile(file: ViewerFileItem): String {
        val encoded = Uri.encode(file.id)
        return when (file.viewerKind) {
            ViewerKind.PDF -> "pdf_viewer/$encoded"
            ViewerKind.DOCX -> "docx_viewer/$encoded"
            ViewerKind.PPTX -> "pptx_viewer/$encoded"
            ViewerKind.SPREADSHEET -> "sheet_viewer/$encoded"
            ViewerKind.IMAGE -> "image_viewer/$encoded"
            ViewerKind.VIDEO, ViewerKind.AUDIO -> "video_viewer/$encoded"
            ViewerKind.TEXT -> "text_viewer/$encoded"
            ViewerKind.EPUB -> "epub_viewer/$encoded"
            ViewerKind.UNSUPPORTED -> "unsupported/$encoded"
        }
    }
}

data class PendingExternalFile(
    val uri: Uri,
    val mimeType: String?,
    val eventId: Long = System.nanoTime(),
)

class MainActivity : ComponentActivity() {

    private val pendingExternalFile = mutableStateOf<PendingExternalFile?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractIncomingFile(intent)?.let { pendingExternalFile.value = it }

        setContent {
            UniversalViewerApp(
                pendingExternalFile = pendingExternalFile.value,
                onExternalFileConsumed = { pendingExternalFile.value = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIncomingFile(intent)?.let { pendingExternalFile.value = it }
    }

    @Suppress("DEPRECATION")
    private fun extractIncomingFile(intent: Intent?): PendingExternalFile? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: return null
                PendingExternalFile(uri = uri, mimeType = intent.type)
            }
            Intent.ACTION_SEND -> {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                } ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri ?: return null
                PendingExternalFile(uri = uri, mimeType = intent.type)
            }
            else -> null
        }
    }
}

@Composable
fun UniversalViewerApp(
    pendingExternalFile: PendingExternalFile? = null,
    onExternalFileConsumed: () -> Unit = {},
    viewModel: MainViewModel = viewModel(),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val recentFiles by viewModel.recentFiles.collectAsStateWithLifecycle()
    val indexedFiles by viewModel.indexedSafFiles.collectAsStateWithLifecycle()
    val recentFilesRestored by viewModel.recentFilesRestored.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()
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

    fun navigateToViewer(file: ViewerFileItem) {
        navController.navigate(AppRoutes.routeForFile(file))
    }

    fun openFileInViewer(file: ViewerFileItem) {
        viewModel.verifyAndMarkFileViewed(file) { verified ->
            navigateToViewer(verified)
        }
    }

    fun openReleaseUrlInBrowser(url: String) {
        if (!SemVerComparator.isTrustedReleaseUrl(url)) return
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    // Handle Android Share / Open With intents cleanly
    LaunchedEffect(pendingExternalFile?.eventId) {
        val incoming = pendingExternalFile ?: return@LaunchedEffect
        val imported = viewModel.importExternalUri(incoming.uri, incoming.mimeType)
        onExternalFileConsumed()
        if (imported != null) navigateToViewer(imported)
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                viewModel.importExternalUri(uri)?.let(::navigateToViewer)
            }
        }
    }

    val openFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            navigateTopLevel(AppRoutes.BROWSE)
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
                            onMountFolder = { openFolderLauncher.launch(null) },
                            onSearchQueryChange = viewModel::updateHomeSearch,
                            onBrowseClick = { navigateTopLevel(AppRoutes.BROWSE) },
                            onCategoryClick = { category ->
                                viewModel.openCategoryInBrowser(category)
                                navigateTopLevel(AppRoutes.BROWSE)
                            },
                            onAllRecentClick = { navigateTopLevel(AppRoutes.RECENT) },
                            onOpenFile = ::openFileInViewer,
                            onOpenReleaseUrl = ::openReleaseUrlInBrowser,
                            onDismissUpdate = viewModel::dismissUpdateBanner,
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
                            onRemoveMountedFolder = viewModel::removeMountedFolder,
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
                            onRemoveRecent = viewModel::removeRecentFile,
                            onOpenFilePicker = { openDocumentLauncher.launch(arrayOf("*/*")) },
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
                            onToggleCheckForUpdates = viewModel::setCheckForUpdates,
                            onCheckUpdatesNow = viewModel::checkUpdatesManually,
                            onOpenReleaseUrl = ::openReleaseUrlInBrowser,
                            onClearCache = viewModel::clearPreviewCache,
                        )
                    }

                    composable(
                        route = AppRoutes.PDF_VIEWER,
                        arguments = listOf(navArgument("fileId") { type = NavType.StringType }),
                    ) { entry ->
                        val fileId = Uri.decode(entry.arguments?.getString("fileId").orEmpty())
                        val file = recentFiles.firstOrNull { it.id == fileId }
                            ?: indexedFiles.firstOrNull { it.id == fileId }
                            ?: viewModel.findFileById(fileId)
                        if (file != null) {
                            PdfViewerScreen(
                                file = file,
                                onBack = { navController.popBackStack() },
                                onPageChanged = { page, total ->
                                    viewModel.updateDocumentProgress(file.id, page, total)
                                },
                            )
                        } else {
                            MissingViewerFile(loading = !recentFilesRestored, onBack = { navController.popBackStack() })
                        }
                    }

                    composable(
                        route = AppRoutes.DOCX_VIEWER,
                        arguments = listOf(navArgument("fileId") { type = NavType.StringType }),
                    ) { entry ->
                        val fileId = Uri.decode(entry.arguments?.getString("fileId").orEmpty())
                        val file = recentFiles.firstOrNull { it.id == fileId }
                            ?: indexedFiles.firstOrNull { it.id == fileId }
                            ?: viewModel.findFileById(fileId)
                        if (file != null) {
                            DocxViewerScreen(
                                file = file,
                                onBack = { navController.popBackStack() },
                            )
                        } else {
                            MissingViewerFile(loading = !recentFilesRestored, onBack = { navController.popBackStack() })
                        }
                    }

                    composable(
                        route = AppRoutes.PPTX_VIEWER,
                        arguments = listOf(navArgument("fileId") { type = NavType.StringType }),
                    ) { entry ->
                        val fileId = Uri.decode(entry.arguments?.getString("fileId").orEmpty())
                        val file = recentFiles.firstOrNull { it.id == fileId }
                            ?: indexedFiles.firstOrNull { it.id == fileId }
                            ?: viewModel.findFileById(fileId)
                        if (file != null) {
                            PptxViewerScreen(
                                file = file,
                                onBack = { navController.popBackStack() },
                                onSlideChanged = { slide, total ->
                                    viewModel.updateDocumentProgress(file.id, slide, total)
                                },
                            )
                        } else {
                            MissingViewerFile(loading = !recentFilesRestored, onBack = { navController.popBackStack() })
                        }
                    }

                    composable(
                        route = AppRoutes.SHEET_VIEWER,
                        arguments = listOf(navArgument("fileId") { type = NavType.StringType }),
                    ) { entry ->
                        val fileId = Uri.decode(entry.arguments?.getString("fileId").orEmpty())
                        val file = recentFiles.firstOrNull { it.id == fileId }
                            ?: indexedFiles.firstOrNull { it.id == fileId }
                            ?: viewModel.findFileById(fileId)
                        if (file != null) {
                            SpreadsheetViewerScreen(
                                file = file,
                                onBack = { navController.popBackStack() },
                            )
                        } else {
                            MissingViewerFile(loading = !recentFilesRestored, onBack = { navController.popBackStack() })
                        }
                    }

                    composable(
                        route = AppRoutes.IMAGE_VIEWER,
                        arguments = listOf(navArgument("fileId") { type = NavType.StringType }),
                    ) { entry ->
                        val fileId = Uri.decode(entry.arguments?.getString("fileId").orEmpty())
                        val file = recentFiles.firstOrNull { it.id == fileId }
                            ?: indexedFiles.firstOrNull { it.id == fileId }
                            ?: viewModel.findFileById(fileId)
                        if (file != null) {
                            ImageViewerScreen(
                                file = file,
                                onBack = { navController.popBackStack() },
                            )
                        } else {
                            MissingViewerFile(loading = !recentFilesRestored, onBack = { navController.popBackStack() })
                        }
                    }

                    composable(
                        route = AppRoutes.VIDEO_VIEWER,
                        arguments = listOf(navArgument("fileId") { type = NavType.StringType }),
                    ) { entry ->
                        val fileId = Uri.decode(entry.arguments?.getString("fileId").orEmpty())
                        val file = recentFiles.firstOrNull { it.id == fileId }
                            ?: indexedFiles.firstOrNull { it.id == fileId }
                            ?: viewModel.findFileById(fileId)
                        if (file != null) {
                            VideoViewerScreen(
                                file = file,
                                preferHardwareDecode = uiState.preferences.hardwareDecode,
                                onBack = { navController.popBackStack() },
                            )
                        } else {
                            MissingViewerFile(loading = !recentFilesRestored, onBack = { navController.popBackStack() })
                        }
                    }

                    composable(
                        route = AppRoutes.TEXT_VIEWER,
                        arguments = listOf(navArgument("fileId") { type = NavType.StringType }),
                    ) { entry ->
                        val fileId = Uri.decode(entry.arguments?.getString("fileId").orEmpty())
                        val file = recentFiles.firstOrNull { it.id == fileId }
                            ?: indexedFiles.firstOrNull { it.id == fileId }
                            ?: viewModel.findFileById(fileId)
                        if (file != null) TextViewerScreen(file, onBack = { navController.popBackStack() })
                        else MissingViewerFile(loading = !recentFilesRestored, onBack = { navController.popBackStack() })
                    }

                    composable(
                        route = AppRoutes.EPUB_VIEWER,
                        arguments = listOf(navArgument("fileId") { type = NavType.StringType }),
                    ) { entry ->
                        val fileId = Uri.decode(entry.arguments?.getString("fileId").orEmpty())
                        val file = recentFiles.firstOrNull { it.id == fileId }
                            ?: indexedFiles.firstOrNull { it.id == fileId }
                            ?: viewModel.findFileById(fileId)
                        if (file != null) EpubViewerScreen(file, onBack = { navController.popBackStack() }, onChapterChanged = { chapter, total -> viewModel.updateDocumentProgress(file.id, chapter, total) })
                        else MissingViewerFile(loading = !recentFilesRestored, onBack = { navController.popBackStack() })
                    }

                    composable(
                        route = AppRoutes.UNSUPPORTED_VIEWER,
                        arguments = listOf(navArgument("fileId") { type = NavType.StringType }),
                    ) { entry ->
                        val fileId = Uri.decode(entry.arguments?.getString("fileId").orEmpty())
                        val file = recentFiles.firstOrNull { it.id == fileId }
                            ?: indexedFiles.firstOrNull { it.id == fileId }
                            ?: viewModel.findFileById(fileId)
                        if (file != null) {
                            UnsupportedFileScreen(
                                file = file,
                                onBack = { navController.popBackStack() },
                                onPickAnotherFile = { openDocumentLauncher.launch(arrayOf("*/*")) },
                            )
                        } else {
                            MissingViewerFile(loading = !recentFilesRestored, onBack = { navController.popBackStack() })
                        }
                    }
                }

                AnimatedVisibility(
                    visible = uiState.toasterMessage != null,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            bottom = if (activeTab != null) 96.dp else 24.dp,
                        ),
                ) {
                    GlassCard(
                        shape = RoundedCornerShape(16.dp),
                        elevated = true,
                        hazeState = contentHazeState,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = uiState.toasterMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = uiState.toasterBadge,
                                style = MonoSmallStyle,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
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

@Composable
private fun MissingViewerFile(loading: Boolean, onBack: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (loading) CircularProgressIndicator()
            Text(if (loading) "Restoring file access…" else "File is no longer available. Open it again from Browse.")
            Button(onClick = onBack) { Text("Back") }
        }
    }
}
