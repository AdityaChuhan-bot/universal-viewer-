package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.SpreadsheetDocument
import com.example.engine.SpreadsheetEngine
import com.example.model.FidelityLevel
import com.example.model.ViewerFileItem
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassFidelityBadge
import com.example.ui.components.GlassHeader
import com.example.ui.components.GlassIconButton
import com.example.ui.theme.MonoSmallStyle
import com.example.ui.theme.UniversalTheme
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

@Composable
fun SpreadsheetViewerScreen(
    file: ViewerFileItem,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val extras = UniversalTheme.extras
    val sheetHazeState = remember { HazeState() }
    val horizontalScrollState = rememberScrollState()

    var isLoading by remember(file.id) { mutableStateOf(true) }
    var document by remember(file.id) { mutableStateOf<SpreadsheetDocument?>(null) }
    var errorMessage by remember(file.id) { mutableStateOf<String?>(null) }
    var selectedSheetIndex by remember(file.id) { mutableIntStateOf(0) }
    var searchVisible by remember { mutableStateOf(false) }
    var filterQuery by remember { mutableStateOf("") }
    var selectedCellInfo by remember(file.id) { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(file.id, file.uriString, file.localFilePath) {
        isLoading = true
        errorMessage = null
        document = null
        selectedSheetIndex = 0
        selectedCellInfo = null
        try {
            document = SpreadsheetEngine.load(
                context = context.applicationContext,
                uriString = file.uriString,
                localFilePath = file.localFilePath,
                extension = file.extension,
            )
        } catch (e: Throwable) {
            errorMessage = e.localizedMessage ?: "Unable to parse this spreadsheet."
        } finally {
            isLoading = false
        }
    }

    val activeSheet = document?.sheets?.getOrNull(selectedSheetIndex)
    val filteredRows = remember(activeSheet, filterQuery) {
        val allRows = activeSheet?.rows.orEmpty()
        val q = filterQuery.trim()
        if (q.isEmpty()) {
            allRows.mapIndexed { idx, row -> (activeSheet?.rowNumbers?.getOrNull(idx)?.minus(1) ?: idx) to row }
        } else {
            allRows.mapIndexedNotNull { idx, row ->
                if (row.any { it.contains(q, ignoreCase = true) }) (activeSheet?.rowNumbers?.getOrNull(idx)?.minus(1) ?: idx) to row else null
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent),
    ) {
        when {
            isLoading -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Loading ${file.extension} table…",
                        style = MonoSmallStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            errorMessage != null -> {
                GlassCard(
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                        .testTag("sheet_error_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(34.dp),
                        )
                        Text(
                            text = "Unable to open spreadsheet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            activeSheet != null -> {
                val colCount = activeSheet.columnCount.coerceAtLeast(1)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .hazeSource(sheetHazeState)
                        .testTag("spreadsheet_rows_list"),
                    contentPadding = PaddingValues(
                        top = if (searchVisible) 168.dp else 112.dp,
                        bottom = 120.dp,
                        start = 12.dp,
                        end = 12.dp,
                    ),
                ) {
                    if (activeSheet.truncated) {
                        item {
                            GlassCard(
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp),
                            ) {
                                Text(
                                    text = "Showing first ${activeSheet.rows.size} of ${activeSheet.totalRowsFound} rows (max ${SpreadsheetEngine.MAX_COLS_PER_SHEET} cols) for smooth low-RAM performance.",
                                    style = MonoSmallStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }
                    }

                    // Selected cell value inspector
                    if (selectedCellInfo != null) {
                        item {
                            val (ref, value) = selectedCellInfo!!
                            GlassCard(
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = ref,
                                            style = MonoSmallStyle,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = value.ifBlank { "(empty)" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    GlassIconButton(
                                        icon = Icons.Outlined.Close,
                                        contentDescription = "Dismiss cell preview",
                                        onClick = { selectedCellInfo = null },
                                        size = 32.dp,
                                    )
                                }
                            }
                        }
                    }

                    // Column Letter Header Row (A, B, C...)
                    item {
                        Surface(
                            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            border = BorderStroke(1.dp, extras.outlineVariant.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .horizontalScroll(horizontalScrollState)
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "#",
                                    style = MonoSmallStyle,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier
                                        .width(46.dp)
                                        .padding(horizontal = 8.dp),
                                )
                                for (c in 0 until colCount) {
                                    Text(
                                        text = SpreadsheetEngine.columnIndexToLetters(c),
                                        style = MonoSmallStyle,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier
                                            .width(126.dp)
                                            .padding(horizontal = 8.dp),
                                    )
                                }
                            }
                        }
                    }

                    if (filteredRows.isEmpty()) {
                        item {
                            GlassCard(
                                shape = RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "No rows match this view.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp),
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = filteredRows,
                            key = { _, pair -> pair.first },
                        ) { _, (origRowIdx, row) ->
                            val rowBg = when {
                                origRowIdx == 0 -> if (extras.isDark) Color(0xFF1B212D) else Color(0xFFF3F6FC)
                                origRowIdx % 2 == 1 -> if (extras.isDark) Color(0xFF131720) else Color.White
                                else -> if (extras.isDark) Color(0xFF161B25) else Color(0xFFFAFBFD)
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(rowBg),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .horizontalScroll(horizontalScrollState)
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = (origRowIdx + 1).toString(),
                                        style = MonoSmallStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .width(46.dp)
                                            .padding(horizontal = 8.dp),
                                    )
                                    for (c in 0 until colCount) {
                                        val cellVal = row.getOrNull(c).orEmpty()
                                        val cellRef = "${SpreadsheetEngine.columnIndexToLetters(c)}${origRowIdx + 1}"
                                        Text(
                                            text = cellVal,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = if (origRowIdx == 0) FontWeight.SemiBold else FontWeight.Normal,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .width(126.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { selectedCellInfo = cellRef to cellVal }
                                                .padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                HorizontalDivider(color = extras.outlineVariant.copy(alpha = 0.45f))
                            }
                        }
                    }
                }
            }
        }

        // Top Haze Header + Filter Input
        Column(modifier = Modifier.align(Alignment.TopCenter)) {
            val rowSummary = activeSheet?.let { "${it.rows.size} rows · ${it.columnCount} cols" } ?: file.sizeLabel
            GlassHeader(
                title = file.name,
                subtitle = "${document?.formatLabel ?: file.extension} · $rowSummary",
                leadingIcon = Icons.AutoMirrored.Outlined.ArrowBack,
                onBackClick = onBack,
                backContentDescription = "Back",
                badgeContent = {
                    GlassFidelityBadge(
                        fidelity = if (errorMessage != null) FidelityLevel.EXCLUDED else file.fidelity,
                        compact = true,
                    )
                },
                hazeState = sheetHazeState,
                actions = {
                    GlassIconButton(
                        icon = Icons.Outlined.Search,
                        contentDescription = "Filter rows",
                        onClick = {
                            searchVisible = !searchVisible
                            if (!searchVisible) filterQuery = ""
                        },
                        size = 40.dp,
                        modifier = Modifier.testTag("sheet_search_toggle"),
                    )
                },
            )

            AnimatedVisibility(visible = searchVisible) {
                GlassCard(
                    shape = RoundedCornerShape(14.dp),
                    elevated = true,
                    hazeState = sheetHazeState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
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
                            if (filterQuery.isEmpty()) {
                                Text(
                                    text = "Filter rows in sheet…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            BasicTextField(
                                value = filterQuery,
                                onValueChange = { filterQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sheet_filter_input"),
                            )
                        }
                        if (filterQuery.isNotEmpty()) {
                            GlassIconButton(
                                icon = Icons.Outlined.Close,
                                contentDescription = "Clear filter",
                                onClick = { filterQuery = "" },
                                size = 36.dp,
                            )
                        }
                    }
                }
            }
        }

        // Bottom Multi-Sheet Selector Dock
        val sheets = document?.sheets.orEmpty()
        AnimatedVisibility(
            visible = sheets.size > 1 && errorMessage == null,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            GlassCard(
                shape = RoundedCornerShape(18.dp),
                elevated = true,
                hazeState = sheetHazeState,
                modifier = Modifier.fillMaxWidth(),
            ) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(sheets) { idx, sheet ->
                        val active = idx == selectedSheetIndex
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else extras.surfaceContainerHigh,
                                )
                                .clickable {
                                    selectedSheetIndex = idx
                                    selectedCellInfo = null
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                .testTag("sheet_tab_$idx"),
                        ) {
                            Text(
                                text = sheet.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
