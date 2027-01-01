package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.FileRepository
import com.example.data.GitHubUpdateChecker
import com.example.data.PreferencesRepository
import com.example.data.UpdateCheckResult
import com.example.data.UserPreferences
import com.example.model.BrowserFolder
import com.example.model.FormatCategory
import com.example.model.SortOption
import com.example.model.StorageVolume
import com.example.model.ViewerFileItem
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.SurfaceMaterial
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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

data class BrowserUiState(
    val selectedVolume: StorageVolume = StorageVolume.SAF_FOLDERS,
    val currentFolderId: String? = null,
    val currentFolderTitle: String = "Mounted Folders",
    val safStack: List<BrowserFolder> = emptyList(),
    val activeSafSubfolders: List<BrowserFolder> = emptyList(),
    val activeSafFiles: List<ViewerFileItem> = emptyList(),
    val isLoadingDirectory: Boolean = false,
    val directoryError: String? = null,
    val filterQuery: String = "",
    val selectedCategoryFilter: FormatCategory? = null,
    val sortOption: SortOption = SortOption.NAME,
    val isGridView: Boolean = false,
)

data class UniversalUiState(
    val preferences: UserPreferences = UserPreferences(),
    val freeStorageLabel: String = "LOCAL STORAGE",
    val cacheSizeBytes: Long = 0L,
    val homeSearchQuery: String = "",
    val recentFiles: List<ViewerFileItem> = emptyList(),
    val indexedSafFiles: List<ViewerFileItem> = emptyList(),
    val safRootFolders: List<BrowserFolder> = emptyList(),
    val browser: BrowserUiState = BrowserUiState(),
    val recentFilter: String = "ALL",
    val updateStatus: UpdateCheckResult = UpdateCheckResult.Idle,
    val toasterMessage: String? = null,
    val toasterBadge: String = "LOCAL",
) {
    val allKnownFiles: List<ViewerFileItem>
        get() {
            val byId = LinkedHashMap<String, ViewerFileItem>()
            recentFiles.forEach { byId[it.id] = it }
            indexedSafFiles.forEach { if (!byId.containsKey(it.id)) byId[it.id] = it }
            return byId.values.toList()
        }

    val continueViewingFile: ViewerFileItem?
        get() = recentFiles.firstOrNull { it.isSupportedRenderer && it.isAccessible }
            ?: recentFiles.firstOrNull { it.isAccessible }

    val visibleUpdateBanner: UpdateCheckResult.UpdateAvailable?
        get() {
            if (!preferences.checkForUpdatesEnabled) return null
            val avail = updateStatus as? UpdateCheckResult.UpdateAvailable ?: return null
            return if (avail.info.tagName == preferences.dismissedReleaseTag) null else avail
        }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = PreferencesRepository(application.applicationContext)

    private val _recentFiles = MutableStateFlow<List<ViewerFileItem>>(emptyList())
    private val _indexedSafFiles = MutableStateFlow<List<ViewerFileItem>>(emptyList())
    private val _safRootFolders = MutableStateFlow<List<BrowserFolder>>(emptyList())
    private val _homeSearchQuery = MutableStateFlow("")
    private val _browserState = MutableStateFlow(BrowserUiState())
    private val _recentFilter = MutableStateFlow("ALL")
    private val _cacheSizeBytes = MutableStateFlow(0L)
    private val _updateStatus = MutableStateFlow<UpdateCheckResult>(UpdateCheckResult.Idle)
    val recentFiles: StateFlow<List<ViewerFileItem>> = _recentFiles
    val indexedSafFiles: StateFlow<List<ViewerFileItem>> = _indexedSafFiles
    private val _recentFilesRestored = MutableStateFlow(false)
    val recentFilesRestored: StateFlow<Boolean> = _recentFilesRestored
    private val recentsLoaded = CompletableDeferred<Unit>()
    private var directoryJob: Job? = null
    private val folderIndexJobs = mutableMapOf<String, Job>()
    private val _toaster = MutableStateFlow<Pair<String, String>?>(null)

    private val freeStorageLabel = FileRepository.getAvailableStorageLabel()
    private var updateNetworkCallback: ConnectivityManager.NetworkCallback? = null
    private var lastAutomaticUpdateCheckAt = 0L
    private val automaticUpdateCheckIntervalMs = 6 * 60 * 60 * 1000L

    init {
        viewModelScope.launch {
            refreshCacheSize()

            val prefs = prefsRepo.preferencesFlow.first()

            // Restore metadata first so incoming files never wait on slow document providers.
            val restored = prefs.persistedRecentFiles.map { FileRepository.fromPersistedRecent(it, isAccessible = true) }
            _recentFiles.value = restored
            _recentFilesRestored.value = true
            recentsLoaded.complete(Unit)
            viewModelScope.launch {
                for (file in restored) {
                    val accessible = withContext(Dispatchers.IO) { FileRepository.checkFileAccessible(getApplication(), file) }
                    _recentFiles.update { files ->
                        files.map { if (it.id == file.id && it.openedAtMillis == file.openedAtMillis) it.copy(isAccessible = accessible) else it }
                    }
                }
            }

            // Restore persisted SAF folder mounts across restarts
            prefs.mountedSafTreeUris.forEach { uriStr ->
                runCatching { Uri.parse(uriStr) }.getOrNull()?.let { uri ->
                    mountSafTreeInternal(uri, openImmediately = false, persist = false)
                }
            }

            // Automatically check on launch and whenever a validated internet connection
            // becomes available. Checks are throttled to once every six hours.
            startUpdateNetworkMonitor()
            if (prefs.checkForUpdatesEnabled) {
                checkUpdatesIfOnline(manual = false)
            }
        }
    }

    val uiState: StateFlow<UniversalUiState> = combine(
        prefsRepo.preferencesFlow,
        _homeSearchQuery,
        _recentFiles,
        _indexedSafFiles,
        _safRootFolders,
        _browserState,
        _recentFilter,
        _cacheSizeBytes,
        _updateStatus,
        _toaster,
    ) { values ->
        val prefs = values[0] as UserPreferences
        val homeQuery = values[1] as String
        @Suppress("UNCHECKED_CAST")
        val recents = values[2] as List<ViewerFileItem>
        @Suppress("UNCHECKED_CAST")
        val safFiles = values[3] as List<ViewerFileItem>
        @Suppress("UNCHECKED_CAST")
        val safRoots = values[4] as List<BrowserFolder>
        val browser = values[5] as BrowserUiState
        val recentFilter = values[6] as String
        val cacheBytes = values[7] as Long
        val updateStatus = values[8] as UpdateCheckResult
        @Suppress("UNCHECKED_CAST")
        val toaster = values[9] as Pair<String, String>?

        UniversalUiState(
            preferences = prefs,
            freeStorageLabel = freeStorageLabel,
            cacheSizeBytes = cacheBytes,
            homeSearchQuery = homeQuery,
            recentFiles = recents,
            indexedSafFiles = safFiles,
            safRootFolders = safRoots,
            browser = browser,
            recentFilter = recentFilter,
            updateStatus = updateStatus,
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

    fun setCheckForUpdates(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setCheckForUpdates(enabled)
            if (!enabled) {
                _updateStatus.value = UpdateCheckResult.Idle
            }
        }
    }

    fun dismissUpdateBanner(tag: String) {
        viewModelScope.launch {
            prefsRepo.setDismissedReleaseTag(tag)
        }
    }

    fun checkUpdatesManually() {
        viewModelScope.launch {
            checkUpdatesIfOnline(manual = true)
        }
    }

    private fun startUpdateNetworkMonitor() {
        val connectivity = getApplication<Application>()
            .getSystemService(Application.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        if (updateNetworkCallback != null) return

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                triggerAutomaticUpdateCheck()
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                ) {
                    triggerAutomaticUpdateCheck()
                }
            }
        }
        try {
            connectivity.registerDefaultNetworkCallback(callback)
            updateNetworkCallback = callback
        } catch (_: Exception) {
            // Update checks remain available manually if network monitoring is unavailable.
        }
    }

    private fun triggerAutomaticUpdateCheck() {
        viewModelScope.launch {
            val prefs = prefsRepo.preferencesFlow.first()
            if (prefs.checkForUpdatesEnabled &&
                GitHubUpdateChecker.hasValidatedInternet(getApplication())
            ) {
                checkUpdatesIfOnline(manual = false)
            }
        }
    }

    override fun onCleared() {
        updateNetworkCallback?.let { callback ->
            val connectivity = getApplication<Application>()
                .getSystemService(Application.CONNECTIVITY_SERVICE) as? ConnectivityManager
            runCatching { connectivity?.unregisterNetworkCallback(callback) }
        }
        updateNetworkCallback = null
        super.onCleared()
    }

    private suspend fun checkUpdatesIfOnline(manual: Boolean) {
        if (!manual) {
            val now = System.currentTimeMillis()
            if (now - lastAutomaticUpdateCheckAt < automaticUpdateCheckIntervalMs) return
            lastAutomaticUpdateCheckAt = now
        }
        if (manual) {
            _updateStatus.value = UpdateCheckResult.Checking
        }
        val result = GitHubUpdateChecker.checkLatestRelease(
            context = getApplication(),
            installedVersion = BuildConfig.VERSION_NAME,
        )
        _updateStatus.value = result
        if (manual) {
            when (result) {
                is UpdateCheckResult.Offline -> showToaster("Device offline — update check skipped", "OFFLINE")
                is UpdateCheckResult.UpToDate -> showToaster("Universal Viewer v${BuildConfig.VERSION_NAME} is up to date", "GITHUB")
                is UpdateCheckResult.UpdateAvailable -> {
                    prefsRepo.setDismissedReleaseTag("")
                    showToaster("Release ${result.info.tagName} available", "UPDATE")
                }
                is UpdateCheckResult.Failed -> showToaster(result.reason, "GITHUB")
                else -> Unit
            }
        }
    }

    fun clearPreviewCache() {
        viewModelScope.launch {
            val freed = withContext(Dispatchers.IO) {
                FileRepository.clearCacheDir(getApplication())
            }
            refreshCacheSize()
            val msg = if (freed > 0L) {
                "Cache cleared · ${FileRepository.formatBytes(freed)} freed"
            } else {
                "Cache already empty · 0 B"
            }
            showToaster(msg, "LOCAL")
        }
    }

    private fun refreshCacheSize() {
        viewModelScope.launch(Dispatchers.IO) {
            _cacheSizeBytes.value = FileRepository.computeCacheSizeBytes(getApplication())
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
        directoryJob?.cancel()
        _browserState.update {
            it.copy(
                selectedVolume = volume,
                currentFolderId = null,
                currentFolderTitle = volume.label,
                safStack = emptyList(),
                activeSafSubfolders = emptyList(),
                activeSafFiles = emptyList(),
                directoryError = null,
                selectedCategoryFilter = null,
                isLoadingDirectory = false,
            )
        }
    }

    fun openCategoryInBrowser(category: FormatCategory) {
        directoryJob?.cancel()
        _browserState.update {
            it.copy(
                selectedVolume = StorageVolume.RECENTS,
                currentFolderId = null,
                currentFolderTitle = category.label,
                safStack = emptyList(),
                selectedCategoryFilter = category,
                isLoadingDirectory = false,
                activeSafSubfolders = emptyList(),
                activeSafFiles = emptyList(),
                directoryError = null,
                filterQuery = "",
            )
        }
    }

    fun clearCategoryFilter() {
        _browserState.update {
            it.copy(
                selectedCategoryFilter = null,
                currentFolderTitle = if (it.currentFolderId == null) it.selectedVolume.label else it.currentFolderTitle,
            )
        }
    }

    fun openFolder(folder: BrowserFolder) {
        if (folder.safTreeUri != null && folder.safDocumentId != null) {
            loadSafFolder(folder, pushToStack = true)
        }
    }

    fun removeMountedFolder(folder: BrowserFolder) {
        val treeUri = folder.safTreeUri ?: return
        if (_browserState.value.safStack.any { it.safTreeUri == treeUri }) directoryJob?.cancel()
        folderIndexJobs.remove(treeUri)?.cancel()
        viewModelScope.launch {
            prefsRepo.removeSafTreeUri(treeUri)
            val removedTree = Uri.parse(treeUri)
            val treeId = DocumentsContract.getTreeDocumentId(removedTree)
            _indexedSafFiles.update { files ->
                files.filterNot { file ->
                    file.uriString?.let { raw ->
                        runCatching {
                            val uri = Uri.parse(raw)
                            uri.authority == removedTree.authority &&
                                DocumentsContract.getTreeDocumentId(uri) == treeId
                        }.getOrDefault(false)
                    } == true
                }
            }
            _safRootFolders.update { list -> list.filterNot { it.safTreeUri == treeUri } }
            _browserState.update { state ->
                if (state.safStack.any { it.safTreeUri == treeUri }) {
                    state.copy(
                        currentFolderId = null,
                        currentFolderTitle = state.selectedVolume.label,
                        safStack = emptyList(),
                        activeSafSubfolders = emptyList(),
                        activeSafFiles = emptyList(),
                        isLoadingDirectory = false,
                        directoryError = null,
                    )
                } else {
                    state
                }
            }
            showToaster("Removed folder grant: ${folder.name}", "SAF")
        }
    }

    fun navigateUpFolder() {
        directoryJob?.cancel()
        val currentBrowser = _browserState.value
        if (currentBrowser.safStack.size > 1) {
            val poppedStack = currentBrowser.safStack.dropLast(1)
            val parentFolder = poppedStack.last()
            _browserState.update { it.copy(safStack = poppedStack, directoryError = null) }
            loadSafFolder(parentFolder, pushToStack = false)
        } else {
            _browserState.update {
                it.copy(
                    currentFolderId = null,
                    currentFolderTitle = it.selectedVolume.label,
                    safStack = emptyList(),
                    activeSafSubfolders = emptyList(),
                    activeSafFiles = emptyList(),
                    directoryError = null,
                    selectedCategoryFilter = null,
                    isLoadingDirectory = false,
                )
            }
        }
    }

    private fun loadSafFolder(folder: BrowserFolder, pushToStack: Boolean) {
        val treeUriStr = folder.safTreeUri ?: return
        val docId = folder.safDocumentId ?: return

        directoryJob?.cancel()
        directoryJob = viewModelScope.launch {
            _browserState.update { state ->
                val nextStack = if (pushToStack) state.safStack + folder else state.safStack
                state.copy(
                    selectedVolume = StorageVolume.SAF_FOLDERS,
                    currentFolderId = folder.id,
                    currentFolderTitle = nextStack.joinToString(" > ") { it.name },
                    safStack = nextStack,
                    isLoadingDirectory = true,
                    activeSafSubfolders = emptyList(),
                    activeSafFiles = emptyList(),
                    directoryError = null,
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

            if (listing.files.isNotEmpty()) {
                _indexedSafFiles.update { existing ->
                    val incomingIds = listing.files.map { it.id }.toSet()
                    listing.files + existing.filterNot { it.id in incomingIds }
                }
            }

            _browserState.update {
                it.copy(
                    activeSafSubfolders = listing.folders,
                    activeSafFiles = listing.files,
                    isLoadingDirectory = false,
                    directoryError = if (!listing.isAccessible) {
                        "This folder is no longer accessible or its SAF permission was revoked."
                    } else {
                        null
                    },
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
        _recentFiles.update { list ->
            list.map { item ->
                if (item.id == fileId) item.copy(isPinned = !item.isPinned) else item
            }
        }
        persistRecentsAsync()
    }

    fun removeRecentFile(fileId: String) {
        _recentFiles.update { list -> list.filterNot { it.id == fileId } }
        persistRecentsAsync()
        showToaster("Removed from recent list", "LOCAL")
    }

    fun findFileById(fileId: String): ViewerFileItem? {
        return _recentFiles.value.firstOrNull { it.id == fileId }
            ?: _indexedSafFiles.value.firstOrNull { it.id == fileId }
    }

    fun verifyAndMarkFileViewed(file: ViewerFileItem, onReadyToOpen: (ViewerFileItem) -> Unit) {
        viewModelScope.launch {
            recentsLoaded.await()
            val accessible = withContext(Dispatchers.IO) {
                FileRepository.checkFileAccessible(getApplication(), file)
            }
            if (!accessible) {
                _recentFiles.update { list ->
                    list.map { if (it.id == file.id) it.copy(isAccessible = false) else it }
                }
                showToaster("File moved, deleted, or permission expired", "UNAVAILABLE")
                return@launch
            }
            val now = System.currentTimeMillis()
            val updated = file.copy(
                openedAtMillis = now,
                timeAgoLabel = "Just now",
                isAccessible = true,
            )
            upsertRecentFile(updated)
            onReadyToOpen(updated)
        }
    }

    fun updateDocumentProgress(fileId: String, page: Int, totalPages: Int) {
        val current = _recentFiles.value.firstOrNull { it.id == fileId } ?: return
        if (current.lastPage == page && current.totalPages == totalPages) return
        _recentFiles.update { list ->
            list.map { item ->
                if (item.id == fileId) {
                    item.copy(lastPage = page, totalPages = totalPages)
                } else {
                    item
                }
            }
        }
        persistRecentsAsync()
    }

    suspend fun importExternalUri(uri: Uri, explicitMimeType: String? = null): ViewerFileItem? {
        recentsLoaded.await()
        val context = getApplication<Application>().applicationContext
        val item = withContext(Dispatchers.IO) {
            if (uri.scheme.equals("content", ignoreCase = true)) {
                try {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: SecurityException) {
                    // Share/Open With providers often issue only a transient grant.
                } catch (_: IllegalArgumentException) {
                    // Non-document content providers may not support persistent access.
                }
            }
            val candidate = FileRepository.fromDocumentUri(context, uri, explicitMimeType)
            candidate.takeIf { FileRepository.checkFileAccessible(context, it) }
        }
        if (item == null) {
            showToaster("Cannot read this file. Try opening it from the file picker.", "UNAVAILABLE")
            return null
        }
        upsertRecentFile(item)
        showToaster("Opened ${item.name}", "READ-ONLY")
        return findFileById(item.id)
    }

    private fun upsertRecentFile(item: ViewerFileItem) {
        _recentFiles.update { current ->
            val existing = current.firstOrNull { it.id == item.id }
            val merged = item.copy(
                isPinned = existing?.isPinned ?: item.isPinned,
                lastPage = existing?.lastPage ?: item.lastPage,
                totalPages = maxOf(existing?.totalPages ?: 1, item.totalPages),
            )
            (listOf(merged) + current.filterNot { it.id == item.id })
                .take(PreferencesRepository.MAX_PERSISTED_RECENTS)
        }
        persistRecentsAsync()
    }

    private fun persistRecentsAsync() {
        val snapshot = _recentFiles.value.map { FileRepository.toPersistedRecent(it) }
        viewModelScope.launch {
            prefsRepo.saveRecentFiles(snapshot)
        }
    }

    fun importSafFolder(treeUri: Uri) {
        directoryJob?.cancel()
        directoryJob = viewModelScope.launch {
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
            // Provider did not grant persistable permission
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
            dateLabel = if (listing.isAccessible) "SAF Read-Only" else "Access Revoked",
            lastModifiedMillis = System.currentTimeMillis(),
            volume = StorageVolume.SAF_FOLDERS,
            safTreeUri = treeUri.toString(),
            safDocumentId = rootDocId,
            isAccessible = listing.isAccessible,
        )

        _safRootFolders.update { current ->
            listOf(rootFolder) + current.filterNot { it.id == folderId }
        }
        if (listing.files.isNotEmpty()) {
            _indexedSafFiles.update { current ->
                val incomingIds = listing.files.map { it.id }.toSet()
                listing.files + current.filterNot { it.id in incomingIds }
            }
        }
        if (listing.isAccessible) scheduleFolderIndex(treeUri, listing.folders)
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
                    directoryError = if (!listing.isAccessible) "Could not read folder contents." else null,
                    selectedCategoryFilter = null,
                )
            }
            showToaster(
                "Mounted $folderName (${listing.folders.size} folders, ${listing.files.size} files)",
                "SAF",
            )
        }
    }

    /** Index nested directories only within user-granted SAF trees, with strict work bounds. */
    private fun scheduleFolderIndex(treeUri: Uri, subfolders: List<BrowserFolder>) {
        val treeKey = treeUri.toString()
        folderIndexJobs.remove(treeKey)?.cancel()
        folderIndexJobs[treeKey] = viewModelScope.launch {
            val queue = ArrayDeque(subfolders.take(250))
            val visited = mutableSetOf<String>()
            val found = mutableListOf<ViewerFileItem>()
            var scannedFiles = 0
            while (queue.isNotEmpty() && visited.size < 250 && scannedFiles < 5_000) {
                val folder = queue.removeFirst()
                val docId = folder.safDocumentId ?: continue
                if (!visited.add(docId)) continue
                val listing = withContext(Dispatchers.IO) {
                    FileRepository.listSafDirectory(getApplication(), treeUri, docId, folder.id)
                }
                found.addAll(listing.files.take(5_000 - scannedFiles))
                scannedFiles += listing.files.size
                val remainingFolders = (250 - visited.size - queue.size).coerceAtLeast(0)
                queue.addAll(listing.folders.take(remainingFolders))
                if (found.size >= 100 || queue.isEmpty() || scannedFiles >= 5_000) {
                    val batch = found.toList()
                    val ids = batch.mapTo(HashSet()) { it.id }
                    _indexedSafFiles.update { previous -> batch + previous.filterNot { it.id in ids } }
                    found.clear()
                }
            }
        }
    }

    fun categoryCount(category: FormatCategory): Int {
        return uiState.value.allKnownFiles.count { it.category == category }
    }
}
