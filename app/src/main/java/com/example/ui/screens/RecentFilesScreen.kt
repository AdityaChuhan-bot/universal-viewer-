package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.FidelityLevel
import com.example.model.ViewerFileItem
import com.example.ui.UniversalUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassFidelityBadge
import com.example.ui.components.GlassHeader
import com.example.ui.components.LocalContentHazeState
import com.example.ui.theme.MonoSmallStyle
import com.example.ui.theme.UniversalTheme
import dev.chrisbanes.haze.hazeSource

private val recentFilters = listOf(
    "ALL" to "All",
    "PINNED" to "Pinned",
    "SUPPORTED" to "Supported",
    "UNSUPPORTED" to "Unsupported",
)

@Composable
fun RecentFilesScreen(
    uiState: UniversalUiState,
    onSelectFilter: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onOpenFilePicker: () -> Unit,
    onOpenFile: (ViewerFileItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = UniversalTheme.extras
    val contentHazeState = LocalContentHazeState.current
    val filtered = remember(uiState.recentFiles, uiState.recentFilter) {
        val base = uiState.recentFiles.sortedByDescending { it.isPinned }
        when (uiState.recentFilter) {
            "PINNED" -> base.filter { it.isPinned }
            "SUPPORTED" -> base.filter { it.isSupportedRenderer }
            "UNSUPPORTED" -> base.filter { it.fidelity == FidelityLevel.EXCLUDED }
            else -> base
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("recent_list")
                .then(if (contentHazeState != null) Modifier.hazeSource(contentHazeState) else Modifier),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 112.dp,
                bottom = 116.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(recentFilters) { (key, label) ->
                        val selected = uiState.recentFilter == key
                        GlassCard(
                            shape = RoundedCornerShape(12.dp),
                            onClick = { onSelectFilter(key) },
                            modifier = Modifier.testTag("recent_filter_$key"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    )
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                    }
                }
            }

            item {
                GlassCard(shape = RoundedCornerShape(20.dp)) {
                    if (filtered.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = if (uiState.recentFiles.isEmpty()) {
                                    "No recent files yet"
                                } else {
                                    "No files in this filter"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Files you open via SAF or Android Share / Open With will appear here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            if (uiState.recentFiles.isEmpty()) {
                                Button(
                                    onClick = onOpenFilePicker,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("recent_open_file_button"),
                                ) {
                                    Text("Open File")
                                }
                            }
                        }
                    } else {
                        filtered.forEachIndexed { index, file ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 64.dp)
                                    .clickable { onOpenFile(file) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(extras.surfaceContainerHigh),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = iconForFile(file),
                                            contentDescription = null,
                                            tint = if (file.isAccessible) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.error
                                            },
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = file.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (file.isAccessible) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = file.homeMetaSummary(),
                                            style = MonoSmallStyle,
                                            color = if (file.isAccessible) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.error
                                            },
                                            maxLines = 1,
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    GlassFidelityBadge(fidelity = file.fidelity, compact = true)
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onTogglePin(file.id) }
                                            .testTag("pin_button_${file.id}"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (file.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                            contentDescription = if (file.isPinned) "Unpin file" else "Pin file",
                                            tint = if (file.isPinned) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onRemoveRecent(file.id) }
                                            .testTag("remove_recent_${file.id}"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "Remove from recent files",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                            if (index < filtered.lastIndex) {
                                HorizontalDivider(color = extras.outlineVariant.copy(alpha = 0.6f))
                            }
                        }
                    }
                }
            }
        }

        GlassHeader(
            title = "Recent",
            subtitle = "PINNED & HISTORY · ${filtered.size} ITEMS",
            leadingIcon = Icons.Outlined.Schedule,
            hazeState = contentHazeState,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}
