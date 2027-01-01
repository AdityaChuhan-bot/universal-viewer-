package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.FormatCategory
import com.example.model.ViewerFileItem
import com.example.ui.UniversalUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassFidelityBadge
import com.example.ui.components.GlassHeader
import com.example.ui.components.GlassIconButton
import com.example.ui.components.LocalContentHazeState
import com.example.ui.theme.MonoSmallStyle
import com.example.ui.theme.UniversalTheme
import dev.chrisbanes.haze.hazeSource

@Composable
fun HomeDashboardScreen(
    uiState: UniversalUiState,
    categoryCountProvider: (FormatCategory) -> Int,
    onToggleTheme: () -> Unit,
    onOpenSystemPicker: () -> Unit,
    onMountFolder: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onBrowseClick: () -> Unit,
    onCategoryClick: (FormatCategory) -> Unit,
    onAllRecentClick: () -> Unit,
    onOpenFile: (ViewerFileItem) -> Unit,
    onOpenReleaseUrl: (String) -> Unit,
    onDismissUpdate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = UniversalTheme.extras
    val contentHazeState = LocalContentHazeState.current
    val continueFile = uiState.continueViewingFile
    val allKnown = uiState.allKnownFiles

    val filteredFiles = remember(uiState.homeSearchQuery, allKnown) {
        val q = uiState.homeSearchQuery.trim()
        if (q.isEmpty()) {
            emptyList()
        } else {
            allKnown.filter {
                it.name.contains(q, ignoreCase = true) ||
                    it.extension.contains(q, ignoreCase = true) ||
                    it.category.label.contains(q, ignoreCase = true)
            }
        }
    }

    val recentPreview = remember(uiState.recentFiles, continueFile?.id) {
        val others = uiState.recentFiles.filterNot { it.id == continueFile?.id }
        others.take(5).ifEmpty { uiState.recentFiles.take(5) }
    }

    val updateBanner = uiState.visibleUpdateBanner

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_list")
                .then(if (contentHazeState != null) Modifier.hazeSource(contentHazeState) else Modifier),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 112.dp,
                bottom = 116.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Optional non-intrusive GitHub update banner (only when online, enabled, and newer stable exists)
            if (updateBanner != null) {
                item {
                    val info = updateBanner.info
                    GlassCard(
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_update_banner"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.NewReleases,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = "Update Available · ${info.tagName}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                GlassIconButton(
                                    icon = Icons.Outlined.Close,
                                    contentDescription = "Dismiss update notice",
                                    onClick = { onDismissUpdate(info.tagName) },
                                    size = 34.dp,
                                )
                            }
                            Text(
                                text = info.releaseNotes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                Button(
                                    onClick = { onOpenReleaseUrl(info.releaseUrl) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text("View on GitHub", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }

            // Search + Browse Button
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
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (uiState.homeSearchQuery.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.search_home_placeholder),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                BasicTextField(
                                    value = uiState.homeSearchQuery,
                                    onValueChange = onSearchQueryChange,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("home_search_input"),
                                )
                            }
                            if (uiState.homeSearchQuery.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clickable { onSearchQueryChange("") },
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onBrowseClick,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("home_browse_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_browse),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }

            // Live search matches when typing
            if (uiState.homeSearchQuery.isNotBlank()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeaderRow(
                            title = "SEARCH RESULTS",
                            trailingText = "${filteredFiles.size} FOUND",
                        )
                        GlassCard(shape = RoundedCornerShape(20.dp)) {
                            if (filteredFiles.isEmpty()) {
                                Text(
                                    text = "No opened or mounted files match \"${uiState.homeSearchQuery.trim()}\".",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp),
                                )
                            } else {
                                filteredFiles.forEachIndexed { index, file ->
                                    FileRowItem(
                                        file = file,
                                        onClick = { onOpenFile(file) },
                                    )
                                    if (index < filteredFiles.lastIndex) {
                                        HorizontalDivider(
                                            color = extras.outlineVariant.copy(alpha = 0.6f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Continue Viewing Card OR Clean First-Run Local File Opener
            item {
                if (continueFile != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeaderRow(
                            title = stringResource(R.string.section_continue_viewing).uppercase(),
                            trailingText = continueFile.timeAgoLabel,
                        )

                        GlassCard(
                            shape = RoundedCornerShape(20.dp),
                            onClick = { onOpenFile(continueFile) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("continue_viewing_card"),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.secondaryContainer),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = iconForFile(continueFile),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.size(24.dp),
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = continueFile.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val detail = if (continueFile.isPdf && continueFile.totalPages > 1) {
                                                "Page ${continueFile.lastPage} of ${continueFile.totalPages} · ${continueFile.sizeLabel}"
                                            } else {
                                                "${continueFile.extension} · ${continueFile.sizeLabel}"
                                            }
                                            Text(
                                                text = detail,
                                                style = MonoSmallStyle,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))
                                    GlassFidelityBadge(fidelity = continueFile.fidelity)
                                }

                                HorizontalDivider(
                                    color = extras.outlineVariant.copy(alpha = 0.5f),
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = continueFile.cacheSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Button(
                                        onClick = { onOpenFile(continueFile) },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .heightIn(min = 38.dp)
                                            .testTag("resume_button"),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.action_resume),
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    GlassCard(
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_empty_hero"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            Text(
                                text = "Open any local file read-only",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "PDF, DOCX, PPTX, XLSX, XLS, CSV, JPG, PNG, WEBP, HEIC, MP4 & MOV — processed 100% on-device with zero uploads.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = onOpenSystemPicker,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("home_open_file_cta"),
                                ) {
                                    Icon(Icons.Outlined.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Open File")
                                }
                                OutlinedButton(
                                    onClick = onMountFolder,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, extras.outlineVariant.copy(alpha = 0.7f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("home_mount_folder_cta"),
                                ) {
                                    Icon(Icons.Outlined.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Mount Folder")
                                }
                            }
                        }
                    }
                }
            }

            // Format Categories (Dynamic live counts from user's actual opened/mounted files)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeaderRow(
                        title = stringResource(R.string.section_format_categories).uppercase(),
                        trailingText = "${allKnown.size} INDEXED",
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(FormatCategory.entries) { category ->
                            GlassCard(
                                shape = RoundedCornerShape(12.dp),
                                onClick = { onCategoryClick(category) },
                                modifier = Modifier
                                    .widthIn(min = 104.dp)
                                    .testTag("category_card_${category.name.lowercase()}"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = category.icon,
                                        contentDescription = category.label,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = category.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = categoryCountProvider(category).toString(),
                                        style = MonoSmallStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Recent Files Section (Strictly real user history — never fake placeholders)
            if (recentPreview.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.section_pinned_recent).uppercase(),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(R.string.action_all_recent),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onAllRecentClick)
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .testTag("all_recent_link"),
                            )
                        }

                        GlassCard(
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            recentPreview.forEachIndexed { index, file ->
                                FileRowItem(
                                    file = file,
                                    onClick = { onOpenFile(file) },
                                )
                                if (index < recentPreview.lastIndex) {
                                    HorizontalDivider(
                                        color = extras.outlineVariant.copy(alpha = 0.6f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        GlassHeader(
            title = stringResource(R.string.app_name),
            subtitle = uiState.freeStorageLabel,
            leadingIcon = Icons.Outlined.Layers,
            hazeState = contentHazeState,
            actions = {
                GlassIconButton(
                    icon = Icons.Outlined.Contrast,
                    contentDescription = "Toggle light or dark theme",
                    onClick = onToggleTheme,
                    modifier = Modifier.testTag("home_theme_toggle"),
                )
                GlassIconButton(
                    icon = Icons.Outlined.NoteAdd,
                    contentDescription = "Open Android file picker",
                    onClick = onOpenSystemPicker,
                    modifier = Modifier.testTag("home_file_picker"),
                )
            },
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    trailingText: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = trailingText,
            style = MonoSmallStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun FileRowItem(
    file: ViewerFileItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = UniversalTheme.extras
    val iconContainerColor = if (extras.isDark) {
        extras.surfaceContainerHigh
    } else {
        extras.surfaceContainer
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("file_row_${file.id}"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(iconContainerColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = iconForFile(file),
                    contentDescription = null,
                    tint = if (file.isAccessible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (file.isAccessible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = file.homeMetaSummary(),
                    style = MonoSmallStyle,
                    color = if (file.isAccessible) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))
        GlassFidelityBadge(fidelity = file.fidelity, compact = true)
    }
}

fun iconForFile(file: ViewerFileItem): ImageVector {
    return when {
        file.extension.equals("HEIC", ignoreCase = true) ||
            file.extension.equals("HEIF", ignoreCase = true) ||
            file.extension.equals("WEBP", ignoreCase = true) ||
            file.extension.equals("JPG", ignoreCase = true) ||
            file.extension.equals("JPEG", ignoreCase = true) ||
            file.extension.equals("PNG", ignoreCase = true) -> Icons.Outlined.PhotoCamera
        file.extension.equals("PSD", ignoreCase = true) -> Icons.Outlined.Draw
        file.extension.equals("ZIP", ignoreCase = true) -> Icons.Outlined.FolderZip
        file.isPdf -> Icons.Outlined.PictureAsPdf
        file.extension.equals("XLSX", ignoreCase = true) ||
            file.extension.equals("XLS", ignoreCase = true) ||
            file.extension.equals("CSV", ignoreCase = true) -> Icons.Outlined.TableChart
        file.extension.equals("PPTX", ignoreCase = true) -> Icons.Outlined.Slideshow
        file.extension.equals("EPUB", ignoreCase = true) -> Icons.Outlined.MenuBook
        file.extension.equals("MP4", ignoreCase = true) ||
            file.extension.equals("MOV", ignoreCase = true) -> Icons.Outlined.Movie
        file.extension.equals("FLAC", ignoreCase = true) ||
            file.extension.equals("MP3", ignoreCase = true) -> Icons.Outlined.MusicNote
        else -> Icons.Outlined.Description
    }
}
