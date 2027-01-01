package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.SpeakerNotes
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.PptxDocumentEngine
import com.example.engine.PptxPresentation
import com.example.engine.PptxSlide
import com.example.engine.SafeArchiveSupport
import com.example.model.FidelityLevel
import com.example.model.ViewerFileItem
import com.example.ui.components.EmbeddedImagePreview
import com.example.ui.components.SlideVisualPreview
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassFidelityBadge
import com.example.ui.components.GlassHeader
import com.example.ui.components.GlassIconButton
import com.example.ui.theme.MonoMediumStyle
import com.example.ui.theme.MonoSmallStyle
import com.example.ui.theme.UniversalTheme
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

@Composable
fun PptxViewerScreen(
    file: ViewerFileItem,
    onBack: () -> Unit,
    onSlideChanged: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val extras = UniversalTheme.extras
    val slideHazeState = remember { HazeState() }

    var isLoading by remember(file.id) { mutableStateOf(true) }
    var presentation by remember(file.id) { mutableStateOf<PptxPresentation?>(null) }
    var errorMessage by remember(file.id) { mutableStateOf<String?>(null) }
    var currentIndex by remember(file.id) { mutableIntStateOf((file.lastPage - 1).coerceAtLeast(0)) }
    var showNotes by remember { mutableStateOf(true) }

    LaunchedEffect(file.id, file.uriString, file.localFilePath) {
        isLoading = true
        errorMessage = null
        presentation = null
        try {
            val loaded = PptxDocumentEngine.load(
                context = context.applicationContext,
                uriString = file.uriString,
                localFilePath = file.localFilePath,
            )
            presentation = loaded
            currentIndex = currentIndex.coerceIn(0, (loaded.slides.size - 1).coerceAtLeast(0))
        } catch (e: Throwable) {
            errorMessage = e.localizedMessage ?: "Unable to parse this PPTX presentation."
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(presentation, currentIndex) {
        val total = presentation?.slides?.size ?: return@LaunchedEffect
        if (total > 0) {
            onSlideChanged(currentIndex + 1, total)
        }
    }

    val totalSlides = presentation?.slides?.size ?: 0
    val activeSlide: PptxSlide? = presentation?.slides?.getOrNull(currentIndex)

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
                        text = "Parsing PPTX slides…",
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
                        .testTag("pptx_error_card"),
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
                            text = "Unable to open PPTX",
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

            activeSlide != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .hazeSource(slideHazeState)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 112.dp, bottom = 172.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val deck = presentation
                    if (deck != null && activeSlide.layoutElements.isNotEmpty()) {
                        Text("Layout preview · approximate", style = MonoSmallStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Surface(shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)) {
                            SlideVisualPreview(activeSlide, deck)
                        }
                        Text("Extracted content below includes text even when its position could not be resolved.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    // Slide Canvas Card
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (extras.isDark) Color(0xFF171B24) else Color.White,
                        border = BorderStroke(1.dp, extras.outlineVariant.copy(alpha = 0.7f)),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                            .heightIn(min = 240.dp)
                            .testTag("pptx_slide_card_${activeSlide.number}"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "SLIDE ${activeSlide.number} OF $totalSlides",
                                    style = MonoSmallStyle,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                if (activeSlide.imageBytesList.isNotEmpty()) {
                                    Text(
                                        text = "${activeSlide.imageBytesList.size} IMG",
                                        style = MonoSmallStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            if (!activeSlide.title.isNullOrBlank()) {
                                Text(
                                    text = activeSlide.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                HorizontalDivider(color = extras.outlineVariant.copy(alpha = 0.5f))
                            }

                            if (activeSlide.paragraphs.isEmpty() &&
                                activeSlide.tables.isEmpty() &&
                                activeSlide.imageBytesList.isEmpty() &&
                                activeSlide.title.isNullOrBlank()
                            ) {
                                Text(
                                    text = "This slide has no extractable text or images.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            activeSlide.paragraphs.forEach { para ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = (para.level * 14).dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    if (!para.isTitle) {
                                        Text(
                                            text = "• ",
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                        )
                                    }
                                    Text(
                                        text = para.text,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (para.isBold) FontWeight.SemiBold else FontWeight.Normal,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }

                            activeSlide.tables.forEach { table ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (extras.isDark) extras.surfaceContainerHigh
                                            else extras.surfaceContainerLow,
                                        ),
                                ) {
                                    table.forEachIndexed { rIdx, row ->
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            row.forEach { cell ->
                                                Text(
                                                    text = cell.ifBlank { "—" },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = if (rIdx == 0) FontWeight.SemiBold else FontWeight.Normal,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.width(120.dp),
                                                )
                                            }
                                        }
                                        if (rIdx < table.lastIndex) {
                                            HorizontalDivider(color = extras.outlineVariant.copy(alpha = 0.45f))
                                        }
                                    }
                                }
                            }

                            activeSlide.imageBytesList.forEachIndexed { imgIdx, bytes ->
                                EmbeddedImagePreview(
                                    bytes = bytes,
                                    description = "Slide ${activeSlide.number} image ${imgIdx + 1}",
                                    modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp).clip(RoundedCornerShape(10.dp)),
                                )
                            }
                        }
                    }

                    // Speaker Notes Card (when present)
                    if (showNotes && !activeSlide.speakerNotes.isNullOrBlank()) {
                        GlassCard(
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 680.dp)
                                .testTag("pptx_speaker_notes"),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "SPEAKER NOTES",
                                    style = MonoSmallStyle,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = activeSlide.speakerNotes,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Top Haze Header
        GlassHeader(
            title = file.name,
            subtitle = "${file.sizeLabel} · $totalSlides slides",
            leadingIcon = Icons.AutoMirrored.Outlined.ArrowBack,
            onBackClick = onBack,
            backContentDescription = "Back",
            badgeContent = {
                GlassFidelityBadge(
                    fidelity = if (errorMessage != null) FidelityLevel.EXCLUDED else file.fidelity,
                    compact = true,
                )
            },
            hazeState = slideHazeState,
            actions = {
                GlassIconButton(
                    icon = Icons.Outlined.SpeakerNotes,
                    contentDescription = "Toggle speaker notes",
                    onClick = { showNotes = !showNotes },
                    tint = if (showNotes) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    size = 40.dp,
                    modifier = Modifier.testTag("pptx_notes_toggle"),
                )
            },
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // Bottom Slide Navigator Dock
        AnimatedVisibility(
            visible = totalSlides > 0 && errorMessage == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassCard(
                    shape = RoundedCornerShape(18.dp),
                    elevated = true,
                    hazeState = slideHazeState,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(presentation?.slides.orEmpty()) { idx, slide ->
                            val active = idx == currentIndex
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (active) MaterialTheme.colorScheme.primary
                                        else extras.surfaceContainerHigh,
                                    )
                                    .clickable { currentIndex = idx }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .testTag("pptx_slide_chip_${slide.number}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = slide.number.toString(),
                                    style = MonoSmallStyle,
                                    color = if (active) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                    }
                }

                GlassCard(
                    shape = RoundedCornerShape(18.dp),
                    elevated = true,
                    hazeState = slideHazeState,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassIconButton(
                            icon = Icons.Outlined.ChevronLeft,
                            contentDescription = "Previous slide",
                            onClick = { if (currentIndex > 0) currentIndex-- },
                            size = 44.dp,
                            modifier = Modifier.testTag("pptx_prev_slide"),
                        )
                        Text(
                            text = "${currentIndex + 1} / $totalSlides",
                            style = MonoMediumStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("pptx_slide_counter"),
                        )
                        GlassIconButton(
                            icon = Icons.Outlined.ChevronRight,
                            contentDescription = "Next slide",
                            onClick = { if (currentIndex < totalSlides - 1) currentIndex++ },
                            size = 44.dp,
                            modifier = Modifier.testTag("pptx_next_slide"),
                        )
                    }
                }
            }
        }
    }
}
