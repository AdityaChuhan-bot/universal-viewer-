package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import com.example.ui.components.GlassLensRow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BrowserFolder
import com.example.model.FidelityLevel
import com.example.model.SortOption
import com.example.model.StorageVolume
import com.example.model.ViewerFileItem
import com.example.ui.UniversalUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassDialog
import com.example.ui.components.GlassHeader
import com.example.ui.components.GlassIconButton
import com.example.ui.components.LocalContentHazeState
import com.example.ui.theme.MonoSmallStyle
import com.example.ui.theme.UniversalTheme
import dev.chrisbanes.haze.hazeSource

@Composable
fun FileBrowserScreen(
    uiState: UniversalUiState,
    onSelectVolume: (StorageVolume) -> Unit,
    onUpdateFilter: (String) -> Unit,
    onSetSort: (SortOption) -> Unit,
    onToggleViewMode: () -> Unit,
    onOpenFolder: (BrowserFolder) -> Unit,
    onRemoveMountedFolder: (BrowserFolder) -> Unit,
    onNavigateUpFolder: () -> Unit,
    onClearCategoryFilter: () -> Unit,
    onOpenSafFolderPicker: () -> Unit,
    onOpenSafFilePicker: () -> Unit,
    onOpenFile: (ViewerFileItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val browser = uiState.browser
    val extras = UniversalTheme.extras
    val contentHazeState = LocalContentHazeState.current
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val visibleFolders = remember(
        browser.selectedVolume,
        browser.currentFolderId,
        browser.selectedCategoryFilter,
        browser.filterQuery,
        browser.activeSafSubfolders,
        uiState.safRootFolders,
    ) {
        if (browser.selectedCategoryFilter != null) {
            emptyList()
        } else {
            val base = when (browser.selectedVolume) {
                StorageVolume.SAF_FOLDERS -> if (browser.currentFolderId == null) {
                    uiState.safRootFolders
                } else {
                    browser.activeSafSubfolders
                }
                StorageVolume.RECENTS -> emptyList()
                StorageVolume.SD_CARD -> emptyList()
            }
            val q = browser.filterQuery.trim()
            if (q.isEmpty()) base else base.filter { it.name.contains(q, ignoreCase = true) }
        }
    }

    val visibleFiles = remember(
        browser.selectedVolume,
        browser.currentFolderId,
        browser.selectedCategoryFilter,
        browser.filterQuery,
        browser.sortOption,
        browser.activeSafFiles,
        uiState.recentFiles,
        uiState.allKnownFiles,
    ) {
        val base = when {
            browser.selectedCategoryFilter != null -> {
                uiState.allKnownFiles.filter { it.category == browser.selectedCategoryFilter }
            }
            browser.selectedVolume == StorageVolume.SD_CARD -> emptyList()
            browser.selectedVolume == StorageVolume.RECENTS -> uiState.recentFiles
            browser.currentFolderId != null -> browser.activeSafFiles
            else -> emptyList()
        }

        val filtered = browser.filterQuery.trim().let { q ->
            if (q.isEmpty()) base else base.filter {
                it.name.contains(q, ignoreCase = true) || it.extension.contains(q, ignoreCase = true)
            }
        }

        when (browser.sortOption) {
            SortOption.NAME -> filtered.sortedBy { it.name.lowercase() }
            SortOption.SIZE -> filtered.sortedByDescending { it.sizeBytes }
            SortOption.DATE -> filtered.sortedByDescending { it.lastModifiedMillis }
            SortOption.FIDELITY -> filtered.sortedBy { it.fidelity.ordinal }
        }
    }

    val needsSafPrompt = (browser.selectedVolume == StorageVolume.SD_CARD) ||
        (browser.selectedVolume == StorageVolume.SAF_FOLDERS &&
            browser.currentFolderId == null &&
            uiState.safRootFolders.isEmpty() &&
            browser.selectedCategoryFilter == null)

    val canNavigateUp = browser.currentFolderId != null || browser.selectedCategoryFilter != null

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("browse_list")
                .then(if (contentHazeState != null) Modifier.hazeSource(contentHazeState) else Modifier),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 112.dp,
                bottom = 116.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Volume Selector Tabs
            item {
                GlassCard(shape = RoundedCornerShape(20.dp)) {
                    GlassLensRow(
                        count = StorageVolume.entries.size,
                        selectedIndex = browser.selectedVolume.ordinal,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                    ) { glassEnabled ->
                        StorageVolume.entries.forEach { volume ->
                            val selected = volume == browser.selectedVolume
                            val activeBg = if (extras.isDark) {
                                extras.surfaceContainerHigh
                            } else {
                                extras.surfaceContainerLow
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected && !glassEnabled) activeBg else Color.Transparent)
                                    .selectable(selected = selected, role = Role.Tab, onClick = { onSelectVolume(volume) })
                                    .testTag("volume_tab_${volume.name.lowercase()}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = volume.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Filter Input + Sort Dropdown
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GlassCard(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (browser.filterQuery.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.search_browse_placeholder),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                                BasicTextField(
                                    value = browser.filterQuery,
                                    onValueChange = onUpdateFilter,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("browse_filter_input"),
                                )
                            }
                            if (browser.filterQuery.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Clear filter",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable { onUpdateFilter("") },
                                )
                            }
                        }
                    }

                    Box {
                        GlassCard(
                            shape = RoundedCornerShape(16.dp),
                            onClick = { sortMenuExpanded = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("browse_sort_button"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Sort,
                                    contentDescription = "Sort options",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = browser.sortOption.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false },
                        ) {
                            SortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    onClick = {
                                        onSetSort(option)
                                        sortMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (browser.selectedCategoryFilter != null) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .clickable(onClick = onClearCategoryFilter)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Category: ${browser.selectedCategoryFilter.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear category filter",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }

            if (browser.directoryError != null) {
                item {
                    GlassCard(shape = RoundedCornerShape(18.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = browser.directoryError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            if (browser.isLoadingDirectory) {
                item {
                    GlassCard(shape = RoundedCornerShape(20.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Reading SAF directory…",
                                style = MonoSmallStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else if (needsSafPrompt) {
                item {
                    GlassDialog(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("saf_permission_panel"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(extras.surfaceContainerHigh),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FolderOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            Text(
                                text = stringResource(R.string.folder_access_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = stringResource(R.string.folder_access_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = onOpenSafFolderPicker,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("select_folder_button"),
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_select_folder),
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                                OutlinedButton(
                                    onClick = onOpenSafFilePicker,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("pick_single_file_button"),
                                ) {
                                    Text(
                                        text = "Pick File",
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val folderWord = if (visibleFolders.size == 1) "FOLDER" else "FOLDERS"
                        val fileWord = if (visibleFiles.size == 1) "FILE" else "FILES"
                        val summary = if (visibleFolders.isNotEmpty()) {
                            "${visibleFolders.size} $folderWord · ${visibleFiles.size} $fileWord"
                        } else {
                            "${visibleFiles.size} $fileWord"
                        }
                        Text(
                            text = summary,
                            style = MonoSmallStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = if (browser.isGridView) "GRID VIEW" else "LIST VIEW",
                            style = MonoSmallStyle,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                if (visibleFolders.isEmpty() && visibleFiles.isEmpty()) {
                    item {
                        GlassCard(shape = RoundedCornerShape(20.dp)) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(32.dp),
                                )
                                Text(
                                    text = "No files here yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Mount a device folder via Storage Access Framework or pick any file to view read-only.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                Button(
                                    onClick = onOpenSafFilePicker,
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text("Open File")
                                }
                            }
                        }
                    }
                } else if (browser.isGridView) {
                    val gridEntries = buildList<Any> {
                        addAll(visibleFolders)
                        addAll(visibleFiles)
                    }
                    val rows = gridEntries.chunked(2)
                    items(rows.size) { rowIndex ->
                        val pair = rows[rowIndex]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            pair.forEach { entry ->
                                when (entry) {
                                    is BrowserFolder -> FolderGridCard(
                                        folder = entry,
                                        onClick = { onOpenFolder(entry) },
                                        modifier = Modifier.weight(1f),
                                    )
                                    is ViewerFileItem -> FileGridCard(
                                        file = entry,
                                        onClick = { onOpenFile(entry) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    if (visibleFolders.isNotEmpty()) {
                        item {
                            GlassCard(shape = RoundedCornerShape(20.dp)) {
                                visibleFolders.forEachIndexed { index, folder ->
                                    val isRootMount = browser.currentFolderId == null && folder.parentId == null
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 56.dp)
                                            .minimumInteractiveComponentSize()
                                            .clickable { onOpenFolder(folder) }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Folder,
                                                contentDescription = null,
                                                tint = if (folder.isAccessible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(22.dp),
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = folder.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                val sub = if (folder.itemCount >= 0) {
                                                    "${folder.itemCount} items · ${folder.dateLabel}"
                                                } else {
                                                    "Folder · ${folder.dateLabel}"
                                                }
                                                Text(
                                                    text = sub,
                                                    style = MonoSmallStyle,
                                                    color = if (folder.isAccessible) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                                                )
                                            }
                                        }
                                        if (isRootMount) {
                                            GlassIconButton(
                                                icon = Icons.Outlined.DeleteOutline,
                                                contentDescription = "Remove mounted folder",
                                                onClick = { onRemoveMountedFolder(folder) },
                                                size = 38.dp,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    if (index < visibleFolders.lastIndex) {
                                        HorizontalDivider(color = extras.outlineVariant.copy(alpha = 0.6f))
                                    }
                                }
                            }
                        }
                    }
                    if (visibleFiles.isNotEmpty()) {
                        item {
                            GlassCard(shape = RoundedCornerShape(20.dp)) {
                                visibleFiles.forEachIndexed { index, file ->
                                    FileRowItem(
                                        file = file,
                                        onClick = { onOpenFile(file) },
                                    )
                                    if (index < visibleFiles.lastIndex) {
                                        HorizontalDivider(color = extras.outlineVariant.copy(alpha = 0.6f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        GlassHeader(
            title = stringResource(R.string.nav_browse),
            subtitle = "${browser.selectedVolume.label} > ${browser.currentFolderTitle}",
            leadingIcon = if (canNavigateUp) Icons.AutoMirrored.Outlined.ArrowBack else Icons.Outlined.FolderOpen,
            onBackClick = if (canNavigateUp) {
                {
                    if (browser.selectedCategoryFilter != null) onClearCategoryFilter()
                    else onNavigateUpFolder()
                }
            } else {
                null
            },
            backContentDescription = "Up to parent folder",
            hazeState = contentHazeState,
            actions = {
                GlassIconButton(
                    icon = if (browser.isGridView) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView,
                    contentDescription = if (browser.isGridView) "Switch to list view" else "Switch to grid view",
                    onClick = onToggleViewMode,
                    size = 40.dp,
                    modifier = Modifier.testTag("browse_view_toggle"),
                )
                GlassIconButton(
                    icon = Icons.Outlined.NoteAdd,
                    contentDescription = "Open document via SAF",
                    onClick = onOpenSafFilePicker,
                    size = 40.dp,
                    modifier = Modifier.testTag("browse_file_picker"),
                )
                GlassIconButton(
                    icon = Icons.Outlined.CreateNewFolder,
                    contentDescription = "Mount folder via SAF",
                    onClick = onOpenSafFolderPicker,
                    size = 40.dp,
                    modifier = Modifier.testTag("browse_saf_picker"),
                )
            },
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun FolderGridCard(
    folder: BrowserFolder,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassCard(
        shape = RoundedCornerShape(20.dp),
        onClick = onClick,
        modifier = modifier.testTag("folder_card_${folder.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Text(
                    text = if (folder.itemCount >= 0) folder.itemCount.toString() else "DIR",
                    style = MonoSmallStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = folder.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = folder.dateLabel,
                style = MonoSmallStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun FileGridCard(
    file: ViewerFileItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = UniversalTheme.extras
    val isUnsupported = file.fidelity == FidelityLevel.EXCLUDED

    val badgeBg = if (isUnsupported) {
        extras.fidelityUnsupportedContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val badgeFg = if (isUnsupported) {
        extras.onFidelityUnsupportedContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }

    val (statusIcon, statusTint) = when (file.fidelity) {
        FidelityLevel.FULL -> Icons.Outlined.CheckCircle to extras.fidelityFull
        FidelityLevel.PARTIAL -> Icons.Outlined.WarningAmber to extras.fidelityPartial
        FidelityLevel.BASIC -> Icons.Outlined.Visibility to extras.fidelityBasic
        FidelityLevel.EXCLUDED -> Icons.Outlined.Block to MaterialTheme.colorScheme.error
    }

    GlassCard(
        shape = RoundedCornerShape(20.dp),
        onClick = onClick,
        modifier = modifier.testTag("file_card_${file.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = file.extension,
                    style = MonoSmallStyle,
                    color = badgeFg,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(badgeBg)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
                Icon(
                    imageVector = statusIcon,
                    contentDescription = file.fidelity.name,
                    tint = statusTint,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = file.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${file.sizeLabel} · ${file.dateLabel}",
                style = MonoSmallStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
