package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import com.example.ui.components.GlassLensRow
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.FileRepository
import com.example.data.UpdateCheckResult
import com.example.ui.UniversalUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassHeader
import com.example.ui.components.LocalContentHazeState
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.MonoSmallStyle
import com.example.ui.theme.SurfaceMaterial
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.UniversalTheme
import dev.chrisbanes.haze.hazeSource

@Composable
fun SettingsScreen(
    uiState: UniversalUiState,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectAccentPreset: (AccentPreset) -> Unit,
    onSelectSurfaceMaterial: (SurfaceMaterial) -> Unit,
    onToggleHardwareDecode: (Boolean) -> Unit,
    onToggleCheckForUpdates: (Boolean) -> Unit,
    onCheckUpdatesNow: () -> Unit,
    onOpenReleaseUrl: (String) -> Unit,
    onClearCache: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val prefs = uiState.preferences
    val extras = UniversalTheme.extras
    val contentHazeState = LocalContentHazeState.current
    val themeStateText = when (prefs.themeMode) {
        ThemeMode.LIGHT -> "LIGHT"
        ThemeMode.DARK -> "DARK"
        ThemeMode.SYSTEM -> "SYSTEM"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("settings_list")
                .then(if (contentHazeState != null) Modifier.hazeSource(contentHazeState) else Modifier),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 112.dp,
                bottom = 132.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            // Live Appearance Preview GlassCard
            item {
                GlassCard(
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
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
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(prefs.accentPreset.swatchColor),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Palette,
                                    contentDescription = null,
                                    tint = if (prefs.accentPreset == AccentPreset.GLACIER_WHITE) {
                                        Color(0xFF0F172A)
                                    } else {
                                        Color.White
                                    },
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Liquid Glass Preview",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "$themeStateText · ${prefs.accentPreset.upperName} · ${prefs.surfaceMaterial.summaryName}",
                                    style = MonoSmallStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Text(
                            text = "ACTIVE",
                            style = MonoSmallStyle,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            // Appearance & Colour Options
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.section_appearance).uppercase(),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    GlassCard(shape = RoundedCornerShape(20.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Theme Mode",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = themeStateText,
                                        style = MonoSmallStyle,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }

                                SegmentedSelectorRow(
                                    items = ThemeMode.entries,
                                    selectedItem = prefs.themeMode,
                                    labelProvider = { it.label },
                                    tagPrefix = "theme_mode",
                                    onSelect = onSelectThemeMode,
                                )
                            }

                            HorizontalDivider(color = extras.outlineVariant.copy(alpha = 0.6f))

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Colour Theme Preset",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = prefs.accentPreset.upperName,
                                        style = MonoSmallStyle,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }

                                val presetRows = AccentPreset.entries.chunked(2)
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    presetRows.forEach { pair ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            pair.forEach { preset ->
                                                val selected = preset == prefs.accentPreset
                                                val borderColor = if (selected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    extras.outlineVariant.copy(alpha = 0.5f)
                                                }
                                                val cardBg = if (selected) {
                                                    if (extras.isDark) extras.surfaceContainerHigh else extras.surfaceContainerLow
                                                } else {
                                                    Color.Transparent
                                                }

                                                Row(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(cardBg)
                                                        .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                                                        .clickable { onSelectAccentPreset(preset) }
                                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                                        .testTag("accent_preset_${preset.name.lowercase()}"),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(24.dp)
                                                            .clip(CircleShape)
                                                            .background(preset.swatchColor)
                                                            .border(
                                                                width = if (preset.borderHighlight != null) 2.dp else 1.dp,
                                                                color = preset.borderHighlight
                                                                    ?: extras.outlineVariant.copy(alpha = 0.5f),
                                                                shape = CircleShape,
                                                            ),
                                                    )
                                                    Text(
                                                        text = preset.displayName,
                                                        style = MaterialTheme.typography.labelSmall,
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
                            }

                        }
                    }
                }
            }

            // Separate lazy item keeps Material reachable on short screens.
            item {
                GlassCard(shape = RoundedCornerShape(20.dp)) {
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
                            Text(
                                text = "Surface Material",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = prefs.surfaceMaterial.upperName,
                                style = MonoSmallStyle,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }

                        SegmentedSelectorRow(
                            items = SurfaceMaterial.entries,
                            selectedItem = prefs.surfaceMaterial,
                            labelProvider = { it.displayName },
                            tagPrefix = "surface_material",
                            onSelect = onSelectSurfaceMaterial,
                        )
                    }
                }
            }

            // Storage & Privacy (100% real cacheDir stats)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.section_storage_privacy).uppercase(),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    GlassCard(shape = RoundedCornerShape(20.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Prefer Hardware Video Decode",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Prefer device codecs; software codecs are tried when available",
                                        style = MonoSmallStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = prefs.hardwareDecode,
                                    onCheckedChange = onToggleHardwareDecode,
                                    modifier = Modifier.testTag("hardware_decode_switch"),
                                )
                            }

                            HorizontalDivider(color = extras.outlineVariant.copy(alpha = 0.6f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Local App Cache",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${FileRepository.formatBytes(uiState.cacheSizeBytes)} · 100% Local",
                                        style = MonoSmallStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.testTag("cache_size_label"),
                                    )
                                }
                                OutlinedButton(
                                    onClick = onClearCache,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, extras.outlineVariant.copy(alpha = 0.7f)),
                                    modifier = Modifier
                                        .heightIn(min = 44.dp)
                                        .testTag("clear_cache_button"),
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_clear_cache),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Optional GitHub Releases Update Check
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "UPDATES · GITHUB RELEASES",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    GlassCard(shape = RoundedCornerShape(20.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Check for GitHub Updates",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Optional · Only when online · No auto-install",
                                        style = MonoSmallStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = prefs.checkForUpdatesEnabled,
                                    onCheckedChange = onToggleCheckForUpdates,
                                    modifier = Modifier.testTag("updates_enabled_switch"),
                                )
                            }

                            HorizontalDivider(color = extras.outlineVariant.copy(alpha = 0.6f))

                            val statusText = when (val st = uiState.updateStatus) {
                                is UpdateCheckResult.Idle -> "Installed v${BuildConfig.VERSION_NAME}"
                                is UpdateCheckResult.Checking -> "Checking GitHub Releases…"
                                is UpdateCheckResult.Offline -> "Offline — local mode active"
                                is UpdateCheckResult.UpToDate -> "Up to date (v${BuildConfig.VERSION_NAME})"
                                is UpdateCheckResult.UpdateAvailable -> "New stable release: ${st.info.tagName}"
                                is UpdateCheckResult.Failed -> st.reason
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Release Status",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = statusText,
                                        style = MonoSmallStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                OutlinedButton(
                                    onClick = onCheckUpdatesNow,
                                    enabled = uiState.updateStatus !is UpdateCheckResult.Checking,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, extras.outlineVariant.copy(alpha = 0.7f)),
                                    modifier = Modifier
                                        .heightIn(min = 44.dp)
                                        .testTag("check_updates_button"),
                                ) {
                                    if (uiState.updateStatus is UpdateCheckResult.Checking) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                        )
                                    } else {
                                        Text(
                                            text = "Check Now",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }

                            val available = uiState.updateStatus as? UpdateCheckResult.UpdateAvailable
                            if (available != null) {
                                HorizontalDivider(color = extras.outlineVariant.copy(alpha = 0.6f))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = available.info.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = available.info.releaseNotes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Button(
                                        onClick = { onOpenReleaseUrl(available.info.releaseUrl) },
                                        shape = RoundedCornerShape(12.dp),
                                    ) {
                                        Text("Open Official GitHub Release")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        GlassHeader(
            title = stringResource(R.string.nav_settings),
            subtitle = "APPEARANCE · PRIVACY · UPDATES",
            leadingIcon = Icons.Outlined.Settings,
            hazeState = contentHazeState,
            actions = {
                Text(
                    text = "v${BuildConfig.VERSION_NAME}",
                    style = MonoSmallStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 4.dp),
                )
            },
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun <T> SegmentedSelectorRow(
    items: List<T>,
    selectedItem: T,
    labelProvider: (T) -> String,
    tagPrefix: String,
    onSelect: (T) -> Unit,
) {
    val extras = UniversalTheme.extras
    val trackColor = if (extras.isDark) extras.surfaceContainerHigh else extras.surfaceContainer
    val activeColor = if (extras.isDark) extras.surfaceContainerLow else extras.surfaceContainerLowest

    GlassLensRow(
        count = items.size,
        selectedIndex = items.indexOf(selectedItem),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(trackColor)
            .border(1.dp, extras.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(4.dp),
    ) { glassEnabled ->
        items.forEach { item ->
            val selected = item == selectedItem
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected && !glassEnabled) activeColor else Color.Transparent)
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(item) })
                    .padding(horizontal = 6.dp, vertical = 8.dp)
                    .testTag("${tagPrefix}_${labelProvider(item).lowercase().replace(" ", "_")}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = labelProvider(item),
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
