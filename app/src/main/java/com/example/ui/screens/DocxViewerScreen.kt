package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TextDecrease
import androidx.compose.material.icons.outlined.TextIncrease
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.DocTextAlign
import com.example.engine.DocxBlock
import com.example.engine.DocxDocument
import com.example.engine.DocxDocumentEngine
import com.example.engine.SafeArchiveSupport
import com.example.engine.StyledTextRun
import com.example.model.FidelityLevel
import com.example.model.ViewerFileItem
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassDialog
import com.example.ui.components.GlassFidelityBadge
import com.example.ui.components.GlassHeader
import com.example.ui.components.GlassIconButton
import com.example.ui.theme.MonoSmallStyle
import com.example.ui.theme.UniversalTheme
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlin.math.roundToInt

@Composable
fun DocxViewerScreen(
    file: ViewerFileItem,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val extras = UniversalTheme.extras
    val docHazeState = remember { HazeState() }

    var isLoading by remember(file.id) { mutableStateOf(true) }
    var document by remember(file.id) { mutableStateOf<DocxDocument?>(null) }
    var errorMessage by remember(file.id) { mutableStateOf<String?>(null) }

    var fontScale by remember { mutableFloatStateOf(1.0f) }
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showInfo by remember { mutableStateOf(false) }

    LaunchedEffect(file.id, file.uriString, file.localFilePath) {
        isLoading = true
        errorMessage = null
        document = null
        try {
            document = DocxDocumentEngine.load(
                context = context.applicationContext,
                uriString = file.uriString,
                localFilePath = file.localFilePath,
            )
        } catch (e: Throwable) {
            errorMessage = e.localizedMessage ?: "Unable to parse this DOCX file."
        } finally {
            isLoading = false
        }
    }

    val displayedBlocks = remember(document, searchQuery) {
        val all = document?.blocks.orEmpty()
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            all
        } else {
            all.filter { block ->
                when (block) {
                    is DocxBlock.Heading -> block.runs.any { it.text.contains(q, ignoreCase = true) }
                    is DocxBlock.Paragraph -> block.runs.any { it.text.contains(q, ignoreCase = true) }
                    is DocxBlock.Table -> block.rows.any { row -> row.any { it.contains(q, ignoreCase = true) } }
                    is DocxBlock.EmbeddedImage -> false
                }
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
                        text = "Parsing DOCX document…",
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
                        .testTag("docx_error_card"),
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
                            text = "Unable to open DOCX",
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

            else -> {
                val doc = document!!
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .hazeSource(docHazeState)
                        .testTag("docx_content_list"),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = if (searchVisible) 168.dp else 112.dp,
                        bottom = 104.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (doc.truncated) {
                        item {
                            GlassCard(
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 680.dp),
                            ) {
                                Text(
                                    text = "Large document truncated to the first ${doc.blocks.size} blocks to protect device memory.",
                                    style = MonoSmallStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }

                    if (displayedBlocks.isEmpty()) {
                        item {
                            GlassCard(
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 680.dp),
                            ) {
                                Text(
                                    text = if (searchQuery.isNotBlank()) {
                                        "No matching paragraphs for \"${searchQuery.trim()}\"."
                                    } else {
                                        "This DOCX file contains no readable text or images."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp),
                                )
                            }
                        }
                    } else {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (extras.isDark) Color(0xFF151921) else Color.White,
                                border = BorderStroke(1.dp, extras.outlineVariant.copy(alpha = 0.6f)),
                                shadowElevation = 3.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 680.dp),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 12.dp),
                                ) {
                                    Text(
                                        text = "${doc.wordCount} WORDS · ${doc.tableCount} TABLES · ${doc.imageCount} IMAGES",
                                        style = MonoSmallStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        itemsIndexed(
                            items = displayedBlocks,
                            key = { idx, _ -> idx },
                        ) { _, block ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (extras.isDark) Color(0xFF151921) else Color.White,
                                border = BorderStroke(1.dp, extras.outlineVariant.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 680.dp),
                            ) {
                                Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                                    when (block) {
                                        is DocxBlock.Heading -> {
                                            val baseSp = when (block.level) {
                                                1 -> 22f
                                                2 -> 19f
                                                3 -> 17f
                                                else -> 15.5f
                                            }
                                            Text(
                                                text = buildStyledText(
                                                    runs = block.runs,
                                                    defaultColor = MaterialTheme.colorScheme.onSurface,
                                                    isDark = extras.isDark,
                                                    highlight = searchQuery.trim(),
                                                    highlightBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                                                ),
                                                fontSize = (baseSp * fontScale).sp,
                                                lineHeight = (baseSp * 1.35f * fontScale).sp,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = block.align.toComposeAlign(),
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }

                                        is DocxBlock.Paragraph -> {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = (block.listDepth * 14).dp),
                                                verticalAlignment = Alignment.Top,
                                            ) {
                                                if (block.isListItem) {
                                                    Text(
                                                        text = "• ",
                                                        fontSize = (15f * fontScale).sp,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                }
                                                Text(
                                                    text = buildStyledText(
                                                        runs = block.runs,
                                                        defaultColor = MaterialTheme.colorScheme.onSurface,
                                                        isDark = extras.isDark,
                                                        highlight = searchQuery.trim(),
                                                        highlightBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                                                    ),
                                                    fontSize = (15f * fontScale).sp,
                                                    lineHeight = (22f * fontScale).sp,
                                                    textAlign = block.align.toComposeAlign(),
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                        }

                                        is DocxBlock.Table -> {
                                            DocxTableView(
                                                rows = block.rows,
                                                fontScale = fontScale,
                                            )
                                        }

                                        is DocxBlock.EmbeddedImage -> {
                                            val bitmap = remember(block.mediaPath) {
                                                SafeArchiveSupport.decodeDownsampledBitmap(block.bytes, 1200)
                                            }
                                            if (bitmap != null) {
                                                Image(
                                                    bitmap = bitmap.asImageBitmap(),
                                                    contentDescription = "Embedded document image",
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(max = 360.dp)
                                                        .clip(RoundedCornerShape(10.dp)),
                                                )
                                            } else {
                                                Text(
                                                    text = "[Embedded image could not be decoded]",
                                                    style = MonoSmallStyle,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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

        // Top Haze Header + Optional Search Bar
        Column(modifier = Modifier.align(Alignment.TopCenter)) {
            GlassHeader(
                title = file.name,
                subtitle = "${file.sizeLabel} · ${document?.wordCount ?: 0} words",
                leadingIcon = Icons.AutoMirrored.Outlined.ArrowBack,
                onBackClick = onBack,
                backContentDescription = "Back",
                badgeContent = {
                    GlassFidelityBadge(
                        fidelity = if (errorMessage != null) FidelityLevel.EXCLUDED else file.fidelity,
                        compact = true,
                    )
                },
                hazeState = docHazeState,
                actions = {
                    GlassIconButton(
                        icon = Icons.Outlined.Search,
                        contentDescription = "Search document",
                        onClick = {
                            searchVisible = !searchVisible
                            if (!searchVisible) searchQuery = ""
                        },
                        size = 40.dp,
                        modifier = Modifier.testTag("docx_search_toggle"),
                    )
                    GlassIconButton(
                        icon = Icons.Outlined.Info,
                        contentDescription = "Document details",
                        onClick = { showInfo = !showInfo },
                        size = 40.dp,
                        modifier = Modifier.testTag("docx_info_button"),
                    )
                },
            )

            AnimatedVisibility(visible = searchVisible) {
                GlassCard(
                    shape = RoundedCornerShape(14.dp),
                    elevated = true,
                    hazeState = docHazeState,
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
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Find in document…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("docx_search_input"),
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            GlassIconButton(
                                icon = Icons.Outlined.Close,
                                contentDescription = "Clear search",
                                onClick = { searchQuery = "" },
                                size = 36.dp,
                            )
                        }
                    }
                }
            }
        }

        // Bottom Text-Zoom Dock
        AnimatedVisibility(
            visible = document != null && errorMessage == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            GlassCard(
                shape = RoundedCornerShape(20.dp),
                elevated = true,
                hazeState = docHazeState,
                modifier = Modifier.widthIn(max = 260.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassIconButton(
                        icon = Icons.Outlined.TextDecrease,
                        contentDescription = "Decrease text size",
                        onClick = { fontScale = (fontScale - 0.1f).coerceAtLeast(0.8f) },
                        size = 40.dp,
                    )
                    Text(
                        text = "${(fontScale * 100f).roundToInt()}%",
                        style = MonoSmallStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    GlassIconButton(
                        icon = Icons.Outlined.TextIncrease,
                        contentDescription = "Increase text size",
                        onClick = { fontScale = (fontScale + 0.1f).coerceAtMost(1.6f) },
                        size = 40.dp,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showInfo && document != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 20.dp),
        ) {
            val doc = document
            if (doc != null) {
                GlassDialog(
                    hazeState = docHazeState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 400.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "DOCX Document Info",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            GlassIconButton(
                                icon = Icons.Outlined.Close,
                                contentDescription = "Close",
                                onClick = { showInfo = false },
                                size = 36.dp,
                            )
                        }
                        HorizontalDivider(color = extras.outlineVariant.copy(alpha = 0.6f))
                        InfoDetailRow("File", file.name)
                        InfoDetailRow("Engine", "Local OOXML PullParser")
                        InfoDetailRow("Blocks", doc.blocks.size.toString())
                        InfoDetailRow("Words", doc.wordCount.toString())
                        InfoDetailRow("Tables", doc.tableCount.toString())
                        InfoDetailRow("Images", doc.imageCount.toString())
                        InfoDetailRow("Size", file.sizeLabel)
                    }
                }
            }
        }
    }
}

@Composable
private fun DocxTableView(
    rows: List<List<String>>,
    fontScale: Float,
) {
    val extras = UniversalTheme.extras
    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .clip(RoundedCornerShape(10.dp))
            .background(if (extras.isDark) extras.surfaceContainerHigh else extras.surfaceContainerLow),
    ) {
        rows.forEachIndexed { rowIndex, row ->
            Row(
                modifier = Modifier
                    .background(
                        if (rowIndex == 0) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                        else Color.Transparent,
                    )
                    .padding(vertical = 8.dp, horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                row.forEach { cell ->
                    Text(
                        text = cell.ifBlank { "—" },
                        fontSize = (13.5f * fontScale).sp,
                        fontWeight = if (rowIndex == 0) FontWeight.SemiBold else FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.width(140.dp),
                    )
                }
            }
            if (rowIndex < rows.lastIndex) {
                HorizontalDivider(color = extras.outlineVariant.copy(alpha = 0.5f))
            }
        }
    }
}

private fun DocTextAlign.toComposeAlign(): TextAlign = when (this) {
    DocTextAlign.START -> TextAlign.Start
    DocTextAlign.CENTER -> TextAlign.Center
    DocTextAlign.END -> TextAlign.End
}

private fun buildStyledText(
    runs: List<StyledTextRun>,
    defaultColor: Color,
    isDark: Boolean,
    highlight: String,
    highlightBg: Color,
): AnnotatedString {
    return buildAnnotatedString {
        runs.forEach { run ->
            val parsedColor = run.hexColor?.let { hex ->
                runCatching {
                    val rgb = hex.toLong(16).toInt()
                    val candidate = Color(0xFF000000.toInt() or rgb)
                    // Avoid unreadable black-on-dark or white-on-light text
                    val lum = (0.299f * candidate.red + 0.587f * candidate.green + 0.114f * candidate.blue)
                    if ((isDark && lum < 0.2f) || (!isDark && lum > 0.9f)) defaultColor else candidate
                }.getOrDefault(defaultColor)
            } ?: defaultColor

            val decoration = when {
                run.underline && run.strikethrough -> TextDecoration.combine(
                    listOf(TextDecoration.Underline, TextDecoration.LineThrough),
                )
                run.underline -> TextDecoration.Underline
                run.strikethrough -> TextDecoration.LineThrough
                else -> TextDecoration.None
            }

            val startIndex = length
            append(run.text)
            addStyle(
                style = SpanStyle(
                    color = parsedColor,
                    fontWeight = if (run.bold) FontWeight.Bold else null,
                    fontStyle = if (run.italic) FontStyle.Italic else null,
                    textDecoration = decoration,
                ),
                start = startIndex,
                end = length,
            )
        }

        if (highlight.isNotEmpty()) {
            val fullText = toString()
            var searchIndex = fullText.indexOf(highlight, ignoreCase = true)
            while (searchIndex >= 0) {
                addStyle(
                    style = SpanStyle(background = highlightBg),
                    start = searchIndex,
                    end = (searchIndex + highlight.length).coerceAtMost(length),
                )
                searchIndex = fullText.indexOf(highlight, startIndex = searchIndex + highlight.length, ignoreCase = true)
            }
        }
    }
}
