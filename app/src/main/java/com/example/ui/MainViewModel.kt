package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FileRepository
import com.example.data.PreferencesRepository
import com.example.data.UserPreferences
import com.example.model.BrowserFolder
import com.example.model.FormatCategory
import com.example.model.SortOption
import com.example.model.StorageVolume
import com.example.model.ViewerFileItem
import com.example.pdf.SamplePdfGenerator
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.SurfaceMaterial
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

data class BrowserUiState(
    val selectedVolume: StorageVolume = StorageVolume.INTERNAL,
    val currentFolderId: String? = null,
    val currentFolderTitle: String = "Workspace",
    val safStack: List<BrowserFolder> = emptyList(),
    val activeSafSubfolders: List<BrowserFolder> = emptyList(),
    val activeSafFiles: List<ViewerFileItem> = emptyList(),
    val isLoadingDirectory: Boolean = false,
    val filterQuery: String = "",
    val selectedCategoryFilter: FormatCategory? = null,
    val sortOption: SortOption = SortOption.NAME,
    val isGridView: Boolean = true,
)

data class UniversalUiState(
    val preferences: UserPreferences = UserPreferences(),
    val freeStorageLabel: String = "68.4 GB FREE · LOCAL",
    val homeSearchQuery: String = "",
    val files: List<ViewerFileItem> = FileRepository.buildInitialFiles(),
    val folders: List<BrowserFolder> = FileRepository.initialFolders,
    val safRootFolders: List<BrowserFolder> = emptyList(),
    val recentFileOrder: List<String> = listOf(
        "arch_spec_pdf",
        "img_4821_heic",
        "q4_budget_xlsx",
        "brand_lockup_psd",
        "product_review_pptx",
        "designing_data_epub",
    ),
    val continueViewingFileId: String = "arch_spec_pdf",
    val browser: BrowserUiState = BrowserUiState(),
    val recentFilter: String = "ALL",
    val toasterMessage: String? = null,
    val toasterBadge: String = "LOCAL",
) {
    val continueViewingFile: ViewerFileItem
        get() = files.firstOrNull { it.id == continueViewingFileId } ?: files.first()

    val orderedRecentFiles: List<ViewerFileItem>
        get() {
            val byId = files.associateBy { it.id }
            val explicit = recentFileOrder.mapNotNull { byId[it] }
            val remaining = files.filter { it.id !in recentFileOrder.toSet() }
            return explicit + remaining
        }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = PreferencesRepository(application.applicationContext)

    private val _files = MutableStateFlow(FileRepository.buildInitialFiles())
    private val _folders = MutableStateFlow(FileRepository.initialFolders)
    private val _safRootFolders = MutableStateFlow<List<BrowserFolder>>(emptyList())
    private val _homeSearchQuery = MutableStateFlow("")
    private val _recentOrder = MutableStateFlow(
        listOf(
            "arch_spec_pdf",
            "img_4821_heic",
            "q4_budget_xlsx",
            "brand_lockup_psd",
            "product_review_pptx",
            "designing_data_epub",
        ),
    )
    private val _continueViewingId = MutableStateFlow("arch_spec_pdf")
    private val _browserState = MutableStateFlow(BrowserUiState())
    private val _recentFilter = MutableStateFlow("ALL")
    private val _toaster = MutableStateFlow<Pair<String, String>?>(null)

    private val freeStorageLabel = FileRepository.getAvailableStorageLabel()

    init {
        // Generate real 54-page Architecture_Spec_v3.pdf on local disk for real PdfRenderer viewing
        viewModelScope.launch {
            val specPdf = SamplePdfGenerator.ensureArchitectureSpecPdf(getApplication())
            val sizeBytes = specPdf.length()
            val sizeLabel = FileRepository.formatBytes(sizeBytes)
            _files.update { current ->
                current.map { item ->
                    if (item.id == "arch_spec_pdf") {
                        item.copy(
                            localFilePath = specPdf.absolutePath,
                            sizeBytes = sizeBytes,
                            sizeLabel = sizeLabel,
                            totalPages = SamplePdfGenerator.DEFAULT_SPEC_PAGE_COUNT,
                        )
                    } else {
                        item
                    }
                }
            }
        }

        // Restore persisted SAF folder trees across restarts
        viewModelScope.launch {
            val prefs = prefsRepo.preferencesFlow.first()
            prefs.mountedSafTreeUris.forEach { uriStr ->
                runCatching { Uri.parse(uriStr) }.getOrNull()?.let { uri ->
                    mountSafTreeInternal(uri, openImmediately = false, persist = false)
                }
            }
        }
    }

    val uiState: StateFlow<UniversalUiState> = combine(
        prefsRepo.preferencesFlow,
        _homeSearchQuery,
        _files,
        _folders,
        _safRootFolders,
        _recentOrder,
        _continueViewingId,
        _browserState,
        _recentFilter,
        _toaster,
    ) { values ->
        val prefs = values[0] as UserPreferences
        val homeQuery = values[1] as String
        @Suppress("UNCHECKED_CAST")
        val files = values[2] as List<ViewerFileItem>
        @Suppress("UNCHECKED_CAST")
        val folders = values[3] as List<BrowserFolder>
        @Suppress("UNCHECKED_CAST")
        val safRoots = values[4] as List<BrowserFolder>
        @Suppress("UNCHECKED_CAST")
        val recentOrder = values[5] as List<String>
        val continueId = values[6] as String
        val browser = values[7] as BrowserUiState
        val recentFilter = values[8] as String
        @Suppress("UNCHECKED_CAST")
        val toaster = values[9] as Pair<String, String>?

        UniversalUiState(
            preferences = prefs,
            freeStorageLabel = freeStorageLabel,
            homeSearchQuery = homeQuery,
            files = files,
            folders = folders,
            safRootFolders = safRoots,
            recentFileOrder = recentOrder,
            continueViewingFileId = continueId,
            browser = browser,
            recentFilter = recentFilter,
            toasterMessage = toaster?.first,
            toasterBadge = toaster?.second ?: "LOCAL",
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UniversalUiState(freeStorageLabel = freeStorageLabel),
    )

    fun toggleQuickTheme() {
        val current = uiState.value.preferences.themeMode
        val next = if (current == ThemeMode.DARK) ThemeMode.LIGHT else ThemeMode.DARK
        viewModelScope.launch { prefsRepo.setThemeMode(next) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setAccentPreset(preset: AccentPreset) {
        viewModelScope.launch { prefsRepo.setAccentPreset(preset) }
    }

    fun setSurfaceMaterial(material: SurfaceMaterial) {
        viewModelScope.launch { prefsRepo.setSurfaceMaterial(material) }
    }

    fun setHardwareDecode(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setHardwareDecode(enabled) }
    }

    fun clearPreviewCache() {
        val prevMb = uiState.value.preferences.previewCacheMb
        viewModelScope.launch {
            prefsRepo.clearPreviewCache()
            val msg = if (prevMb > 0f) {
                "Preview cache cleared · ${String.format(Locale.US, "%.1f", prevMb)} MB freed"
            } else {
                "Preview cache already empty · 0.0 MB"
            }
            showToaster(msg, "LOCAL")
        }
    }

    fun showToaster(message: String, badge: String = "LOCAL") {
        viewModelScope.launch {
            _toaster.value = message to badge
            delay(2800)
            if (_toaster.value?.first == message) {
                _toaster.value = null
            }
        }
    }

    fun updateHomeSearch(query: String) {
        _homeSearchQuery.value = query
    }

    fun selectVolume(volume: StorageVolume) {
        _browserState.update {
            it.copy(
                selectedVolume = volume,
                currentFolderId = null,
                currentFolderTitle = when (volume) {
                    StorageVolume.INTERNAL -> "Workspace"
                    StorageVolume.SD_CARD -> "SD Card"
                    StorageVolume.SAF_FOLDERS -> "SAF Grants"
                },
                safStack = emptyList(),
                activeSafSubfolders = emptyList(),
                activeSafFiles = emptyList(),
                selectedCategoryFilter = null,
            )
        }
    }

    fun openCategoryInBrowser(category: FormatCategory) {
        _browserState.update {
            it.copy(
                selectedVolume = StorageVolume.INTERNAL,
                currentFolderId = null,
                currentFolderTitle = category.label,
                safStack = emptyList(),
                selectedCategoryFilter = category,
                filterQuery = "",
            )
        }
    }

    fun clearCategoryFilter() {
        _browserState.update {
            it.copy(
                selectedCategoryFilter = null,
                currentFolderTitle = if (it.currentFolderId == null) "Workspace" else it.currentFolderTitle,
            )
        }
    }

    fun openFolder(folder: BrowserFolder) {
        if (folder.safTreeUri != null && folder.safDocumentId != null) {
            loadSafFolder(folder, pushToStack = true)
        } else {
            _browserState.update {
                it.copy(
                    currentFolderId = folder.id,
                    currentFolderTitle = folder.name,
                    selectedCategoryFilter = null,
                )
            }
        }
    }

    fun navigateUpFolder() {
        val currentBrowser = _browserState.value
        if (currentBrowser.safStack.size > 1) {
            val poppedStack = currentBrowser.safStack.dropLast(1)
            val parentFolder = poppedStack.last()
            _browserState.update { it.copy(safStack = poppedStack) }
            loadSafFolder(parentFolder, pushToStack = false)
        } else {
            _browserState.update {
                it.copy(
                    currentFolderId = null,
                    currentFolderTitle = when (it.selectedVolume) {
                        StorageVolume.INTERNAL -> "Workspace"
                        StorageVolume.SD_CARD -> "SD Card"
                        StorageVolume.SAF_FOLDERS -> "SAF Grants"
                    },
                    safStack = emptyList(),
                    activeSafSubfolders = emptyList(),
                    activeSafFiles = emptyList(),
                    selectedCategoryFilter = null,
                )
            }
        }
    }

    private fun loadSafFolder(folder: BrowserFolder, pushToStack: Boolean) {
        val treeUriStr = folder.safTreeUri ?: return
        val docId = folder.safDocumentId ?: return

        viewModelScope.launch {
            _browserState.update { state ->
                val nextStack = if (pushToStack) state.safStack + folder else state.safStack
                state.copy(
                    selectedVolume = StorageVolume.SAF_FOLDERS,
                    currentFolderId = folder.id,
                    currentFolderTitle = nextStack.joinToString(" > ") { it.name },
                    safStack = nextStack,
                    isLoadingDirectory = true,
                    selectedCategoryFilter = null,
                )
            }

            val listing = withContext(Dispatchers.IO) {
                FileRepository.listSafDirectory(
                    context = getApplication(),
                    treeUri = Uri.parse(treeUriStr),
                    parentDocId = docId,
                    parentFolderId = folder.id,
                )
            }

            // Merge real SAF files into global files state so Home search/categories/viewer lookup stay in sync
            if (listing.files.isNotEmpty()) {
                _files.update { existing ->
                    val incomingIds = listing.files.map { it.id }.toSet()
                    listing.files + existing.filterNot { it.id in incomingIds }
                }
            }

            _browserState.update {
                it.copy(
                    activeSafSubfolders = listing.folders,
                    activeSafFiles = listing.files,
                    isLoadingDirectory = false,
                )
            }
        }
    }

    fun updateBrowserFilter(query: String) {
        _browserState.update { it.copy(filterQuery = query) }
    }

    fun setSortOption(option: SortOption) {
        _browserState.update { it.copy(sortOption = option) }
    }

    fun toggleBrowserViewMode() {
        _browserState.update { it.copy(isGridView = !it.isGridView) }
    }

    fun setRecentFilter(filter: String) {
        _recentFilter.value = filter
    }

    fun togglePin(fileId: String) {
        _files.update { list ->
            list.map { item ->
                if (item.id == fileId) item.copy(isPinned = !item.isPinned) else item
            }
        }
    }

    fun markFileViewed(fileId: String, page: Int? = null) {
        val file = _files.value.firstOrNull { it.id == fileId }
        if (file?.isPdf == true) {
            _continueViewingId.value = fileId
        }
        _recentOrder.update { order ->
            listOf(fileId) + order.filterNot { it == fileId }
        }
        _files.update { list ->
            list.map { item ->
                if (item.id == fileId) {
                    item.copy(
                        timeAgoLabel = "Just now",
                        lastPage = page ?: item.lastPage,
                    )
                } else {
                    item
                }
            }
        }
    }

    fun updatePdfLastPage(fileId: String, page: Int, totalPages: Int) {
        _files.update { list ->
            list.map { item ->
                if (item.id == fileId) {
                    item.copy(lastPage = page, totalPages = totalPages)
                } else {
                    item
                }
            }
        }
    }

    fun importSafDocument(uri: Uri): ViewerFileItem {
        val context = getApplication<Application>().applicationContext
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (_: SecurityException) {
            // Provider does not support persistable permission
        }
        val item = FileRepository.fromDocumentUri(context, uri)
        _files.update { current ->
            listOf(item) + current.filterNot { it.id == item.id }
        }
        _recentOrder.update { order ->
            listOf(item.id) + order.filterNot { it == item.id }
        }
        if (item.isPdf) {
            _continueViewingId.value = item.id
        }
        showToaster("Opened ${item.name}", "SAF")
        return item
    }

    fun importSafFolder(treeUri: Uri) {
        viewModelScope.launch {
            mountSafTreeInternal(treeUri, openImmediately = true, persist = true)
        }
    }

    private suspend fun mountSafTreeInternal(
        treeUri: Uri,
        openImmediately: Boolean,
        persist: Boolean,
    ) {
        val context = getApplication<Application>().applicationContext
        try {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (_: SecurityException) {
            // Ignore if provider disallows persistable grant
        }

        val rootDocId = try {
            DocumentsContract.getTreeDocumentId(treeUri)
        } catch (_: Exception) {
            return
        }
        val folderName = rootDocId
            .substringAfterLast(':')
            .substringAfterLast('/')
            .ifBlank { "Device Folder" }
        val folderId = "saf_root_${treeUri.toString().hashCode()}"

        val listing = withContext(Dispatchers.IO) {
            FileRepository.listSafDirectory(
                context = context,
                treeUri = treeUri,
                parentDocId = rootDocId,
                parentFolderId = folderId,
            )
        }

        val rootFolder = BrowserFolder(
            id = folderId,
            name = folderName,
            itemCount = listing.folders.size + listing.files.size,
            dateLabel = "SAF Read-Only",
            lastModifiedMillis = System.currentTimeMillis(),
            volume = StorageVolume.SAF_FOLDERS,
            safTreeUri = treeUri.toString(),
            safDocumentId = rootDocId,
        )

        _safRootFolders.update { current ->
            listOf(rootFolder) + current.filterNot { it.id == folderId }
        }
        if (listing.files.isNotEmpty()) {
            _files.update { current ->
                val incomingIds = listing.files.map { it.id }.toSet()
                listing.files + current.filterNot { it.id in incomingIds }
            }
        }
        if (persist) {
            prefsRepo.addSafTreeUri(treeUri.toString())
        }
        if (openImmediately) {
            _browserState.update {
                it.copy(
                    selectedVolume = StorageVolume.SAF_FOLDERS,
                    currentFolderId = rootFolder.id,
                    currentFolderTitle = rootFolder.name,
                    safStack = listOf(rootFolder),
                    activeSafSubfolders = listing.folders,
                    activeSafFiles = listing.files,
                    isLoadingDirectory = false,
                    selectedCategoryFilter = null,
                )
            }
            showToaster(
                "Mounted $folderName (${listing.folders.size} folders, ${listing.files.size} files)",
                "SAF",
            )
        }
    }

    fun categoryCount(category: FormatCategory): Int {
        return _files.value.count { it.category == category }
    }
}
