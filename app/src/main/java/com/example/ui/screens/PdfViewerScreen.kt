package com.example.ui.screens

import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.FileRepository
import com.example.model.FidelityLevel
import com.example.model.ViewerFileItem
import com.example.pdf.PdfDocumentSession
import com.example.pdf.PdfOpenStatus
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassDialog
import com.example.ui.components.GlassFidelityBadge
import com.example.ui.components.GlassHeader
import com.example.ui.components.GlassIconButton
import com.example.ui.theme.LightOutlineVariant
import com.example.ui.theme.LightSurfaceContainerLow
import com.example.ui.theme.MonoMediumStyle
import com.example.ui.theme.MonoSmallStyle
import com.example.ui.theme.UniversalTheme
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class PdfFitMode(val shortLabel: String, val fullLabel: String) {
    WIDTH("Fit W", "Fit to Width"),
    PAGE("Fit P", "Fit to Page"),
}

@Composable
fun PdfViewerScreen(
    file: ViewerFileItem,
    onBack: () -> Unit,
    onPageChanged: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val extras = UniversalTheme.extras
    val coroutineScope = rememberCoroutineScope()

    val pdfHazeState = remember { HazeState() }
    val session = remember(file.id, file.uriString, file.localFilePath) {
        PdfDocumentSession(
            context = context.applicationContext,
            uriString = file.uriString,
            localFilePath = file.localFilePath,
        )
    }
    val sessionState by session.state.collectAsStateWithLifecycle()

    val initialPageIndex = remember(file.id) { (file.lastPage - 1).coerceAtLeast(0) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialPageIndex)

    var zoomPercent by remember { mutableFloatStateOf(100f) }
    var panOffsetX by remember { mutableFloatStateOf(0f) }
    var fitMode by remember { mutableStateOf(PdfFitMode.WIDTH) }
    var isFullscreen by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var passwordInput by remember(file.id) { mutableStateOf("") }
    var passwordVisible by remember(file.id) { mutableStateOf(false) }
    var localPasswordError by remember(file.id) { mutableStateOf<String?>(null) }

    // Open PdfRenderer asynchronously and strictly close + release all bitmaps on exit
    LaunchedEffect(session) {
        session.open()
    }
    DisposableEffect(session) {
        onDispose {
            session.close()
        }
    }

    // Manage Android immersive fullscreen system bars
    DisposableEffect(isFullscreen) {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isFullscreen) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            val w = (view.context as? Activity)?.window
            if (w != null) {
                WindowCompat.getInsetsController(w, view).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    val totalPages = sessionState.pageCount.coerceAtLeast(1)
    val currentPageOneBased by remember {
        derivedStateOf {
            val visible = listState.layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) {
                (listState.firstVisibleItemIndex + 1).coerceIn(1, totalPages)
            } else {
                val viewportCenter =
                    (listState.layoutInfo.viewportStartOffset + listState.layoutInfo.viewportEndOffset) / 2
                val centeredItem = visible.minByOrNull { item ->
                    kotlin.math.abs((item.offset + item.size / 2) - viewportCenter)
                }
                ((centeredItem?.index ?: listState.firstVisibleItemIndex) + 1).coerceIn(1, totalPages)
            }
        }
    }

    LaunchedEffect(currentPageOneBased, sessionState.pageCount) {
        if (sessionState.pageCount > 0) {
            onPageChanged(currentPageOneBased, sessionState.pageCount)
        }
    }

    // Scroll to remembered page once document opens and scrub password from memory
    LaunchedEffect(sessionState.isReady, sessionState.pageCount) {
        if (sessionState.isReady) {
            if (passwordInput.isNotEmpty()) passwordInput = ""
            if (localPasswordError != null) localPasswordError = null
        }
        if (sessionState.pageCount > 0 && initialPageIndex in 0 until sessionState.pageCount) {
            listState.scrollToItem(initialPageIndex)
        }
    }

    val viewportBg = if (extras.isDark) Color(0xFF0C0E12) else LightSurfaceContainerLow

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(viewportBg),
    ) {
        val viewportWidthPx = with(density) { maxWidth.roundToPx() }.coerceAtLeast(480)
        val availableHeightDp = maxHeight
        val availableWidthDp = maxWidth

        // Progressive rendering trigger: only renders visible page(s) + immediate neighbors (n-1, n+1)
        LaunchedEffect(sessionState.pageCount, viewportWidthPx, zoomPercent) {
            if (sessionState.pageCount <= 0) return@LaunchedEffect
            snapshotFlow {
                val info = listState.layoutInfo.visibleItemsInfo
                if (info.isEmpty()) {
                    val idx = listState.firstVisibleItemIndex.coerceIn(0, sessionState.pageCount - 1)
                    idx to idx
                } else {
                    info.first().index to info.last().index
                }
            }
                .distinctUntilChanged()
                .collect { (firstVis, lastVis) ->
                    session.updateVisibleWindow(
                        firstVisible = firstVis,
                        lastVisible = lastVis,
                        viewportWidthPx = viewportWidthPx,
                        zoomScale = zoomPercent / 100f,
                    )
                }
        }

        // Scrollable continuous PDF canvas (Haze source for floating header, page dock & dialogs)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = pdfHazeState)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            if (sessionState.passwordPrompt != null) {
                                // Keep password prompt modal active without dismissing or toggling fullscreen
                            } else if (showInfoDialog) {
                                showInfoDialog = false
                            } else {
                                isFullscreen = !isFullscreen
                            }
                        },
                        onDoubleTap = {
                            if (zoomPercent > 110f) {
                                zoomPercent = 100f
                                panOffsetX = 0f
                            } else {
                                zoomPercent = 175f
                            }
                        },
                    )
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        if (zoom != 1f) {
                            val nextZoom = (zoomPercent * zoom).coerceIn(50f, 250f)
                            zoomPercent = nextZoom
                            if (nextZoom <= 102f) panOffsetX = 0f
                        }
                        if (zoomPercent > 105f && pan.x != 0f) {
                            val maxPan = (viewportWidthPx * ((zoomPercent / 100f) - 1f) * 0.5f)
                                .coerceAtLeast(0f)
                            panOffsetX = (panOffsetX + pan.x).coerceIn(-maxPan, maxPan)
                        }
                    }
                },
        ) {
            when {
                sessionState.isLoading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Opening native PdfRenderer…",
                            style = MonoSmallStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                sessionState.passwordPrompt != null -> {
                    // Clean backdrop behind the frosted GlassDialog password prompt (no error screen)
                    Box(modifier = Modifier.fillMaxSize())
                }

                sessionState.errorMessage != null -> {
                    GlassCard(
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(36.dp),
                            )
                            Text(
                                text = "Unable to render PDF",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = sessionState.errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                else -> {
                    val scale = zoomPercent / 100f
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("pdf_continuous_list"),
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = if (isFullscreen) 16.dp else 108.dp,
                            bottom = if (isFullscreen) 24.dp else 172.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        items(
                            count = sessionState.pageCount,
                            key = { index -> index },
                        ) { pageIndex ->
                            val ratio = sessionState.pageAspectRatios[pageIndex]
                                ?: sessionState.defaultAspectRatio
                            val pageEntry = sessionState.bitmaps[pageIndex]
                            val pageError = sessionState.pageErrors[pageIndex]

                            val fitPageTargetWidth = remember(fitMode, availableHeightDp, availableWidthDp, ratio) {
                                if (fitMode == PdfFitMode.PAGE) {
                                    val targetHeight = (availableHeightDp - 240.dp).coerceAtLeast(280.dp)
                                    (targetHeight * ratio).coerceAtMost(availableWidthDp - 24.dp)
                                } else {
                                    (availableWidthDp - 24.dp).coerceAtMost(560.dp)
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, LightOutlineVariant),
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .widthIn(max = fitPageTargetWidth)
                                    .fillMaxWidth()
                                    .aspectRatio(ratio)
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                        translationX = if (scale > 1.02f) panOffsetX else 0f
                                    }
                                    .testTag("pdf_page_item_${pageIndex + 1}"),
                            ) {
                                if (pageEntry != null) {
                                    Box(Modifier.fillMaxSize()) {
                                        Image(
                                            bitmap = pageEntry.bitmap.asImageBitmap(),
                                            contentDescription = "PDF Page ${pageIndex + 1} of ${sessionState.pageCount}",
                                            contentScale = ContentScale.FillBounds,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                        if (pageError != null) {
                                            Surface(
                                                color = Color.White,
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp),
                                            ) {
                                                OutlinedButton(onClick = { session.retryPage(pageIndex) }) {
                                                    Text("Retry sharper preview")
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.White),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            if (pageError == null) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(24.dp),
                                                    strokeWidth = 2.dp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            } else {
                                                Text(pageError.message, color = Color(0xFF30333B), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                                                OutlinedButton(onClick = { session.retryPage(pageIndex) }) { Text("Retry") }
                                            }
                                            Text(
                                                text = "PAGE ${pageIndex + 1}",
                                                style = MonoSmallStyle,
                                                color = Color(0xFF70737D),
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

        // Floating Haze Glass Header (animates out in Fullscreen)
        AnimatedVisibility(
            visible = !isFullscreen,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            GlassHeader(
                title = file.name,
                subtitle = "${file.sizeLabel} · ${sessionState.pageCount.coerceAtLeast(file.totalPages)}p",
                leadingIcon = Icons.AutoMirrored.Outlined.ArrowBack,
                onBackClick = onBack,
                backContentDescription = "Back to file browser",
                badgeContent = {
                    val fidelity = if (sessionState.errorMessage != null) {
                        FidelityLevel.EXCLUDED
                    } else {
                        FidelityLevel.FULL
                    }
                    GlassFidelityBadge(fidelity = fidelity, compact = true)
                },
                hazeState = pdfHazeState,
                actions = {
                    GlassIconButton(
                        icon = if (isFullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                        contentDescription = "Toggle fullscreen",
                        onClick = { isFullscreen = !isFullscreen },
                        size = 40.dp,
                        modifier = Modifier.testTag("pdf_fullscreen_toggle"),
                    )
                    GlassIconButton(
                        icon = Icons.Outlined.Info,
                        contentDescription = "PDF renderer and memory details",
                        onClick = { showInfoDialog = !showInfoDialog },
                        size = 40.dp,
                        modifier = Modifier.testTag("pdf_info_button"),
                    )
                },
            )
        }

        // Floating Haze Glass Dual-Dock (animates out in Fullscreen or while locked)
        AnimatedVisibility(
            visible = !isFullscreen && sessionState.isReady,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val startPage = (currentPageOneBased - 2).coerceIn(1, (totalPages - 4).coerceAtLeast(1))
                val endPage = (startPage + 4).coerceAtMost(totalPages)

                // Top Pill: Page Strip + Zoom %
                GlassCard(
                    shape = RoundedCornerShape(20.dp),
                    elevated = true,
                    hazeState = pdfHazeState,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "PAGES",
                            style = MonoSmallStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (page in startPage..endPage) {
                                val active = page == currentPageOneBased
                                val chipBg = if (active) {
                                    MaterialTheme.colorScheme.primary
                                } else if (extras.isDark) {
                                    extras.surfaceContainerHigh
                                } else {
                                    extras.surfaceContainer
                                }
                                val chipFg = if (active) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(chipBg)
                                        .clickable {
                                            coroutineScope.launch {
                                                listState.animateScrollToItem((page - 1).coerceIn(0, totalPages - 1))
                                            }
                                        }
                                        .testTag("pdf_page_chip_$page"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = page.toString(),
                                        style = MonoSmallStyle,
                                        color = chipFg,
                                    )
                                }
                            }
                        }

                        Text(
                            text = "${zoomPercent.roundToInt()}%",
                            style = MonoSmallStyle,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                // Bottom Bar: Prev / Page Counter / Next + Zoom Slider + Fit Width/Page Toggle
                GlassCard(
                    shape = RoundedCornerShape(20.dp),
                    elevated = true,
                    hazeState = pdfHazeState,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            GlassIconButton(
                                icon = Icons.Outlined.ChevronLeft,
                                contentDescription = "Previous page",
                                onClick = {
                                    if (currentPageOneBased > 1) {
                                        coroutineScope.launch {
                                            listState.animateScrollToItem(currentPageOneBased - 2)
                                        }
                                    }
                                },
                                size = 40.dp,
                                modifier = Modifier.testTag("pdf_prev_page"),
                            )
                            Text(
                                text = "$currentPageOneBased / $totalPages",
                                style = MonoMediumStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .testTag("pdf_page_counter"),
                            )
                            GlassIconButton(
                                icon = Icons.Outlined.ChevronRight,
                                contentDescription = "Next page",
                                onClick = {
                                    if (currentPageOneBased < totalPages) {
                                        coroutineScope.launch {
                                            listState.animateScrollToItem(currentPageOneBased)
                                        }
                                    }
                                },
                                size = 40.dp,
                                modifier = Modifier.testTag("pdf_next_page"),
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Slider(
                                value = zoomPercent,
                                onValueChange = {
                                    zoomPercent = it
                                    if (it <= 102f) panOffsetX = 0f
                                },
                                valueRange = 50f..250f,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier
                                    .width(78.dp)
                                    .testTag("pdf_zoom_slider"),
                            )
                            OutlinedButton(
                                onClick = {
                                    fitMode = if (fitMode == PdfFitMode.WIDTH) {
                                        PdfFitMode.PAGE
                                    } else {
                                        PdfFitMode.WIDTH
                                    }
                                    zoomPercent = 100f
                                    panOffsetX = 0f
                                },
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, extras.outlineVariant.copy(alpha = 0.7f)),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("pdf_fit_button"),
                            ) {
                                Text(
                                    text = fitMode.shortLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Frosted Haze Glass Info & Progressive Render Telemetry Dialog
        AnimatedVisibility(
            visible = showInfoDialog,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 20.dp),
        ) {
            GlassDialog(
                hazeState = pdfHazeState,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .testTag("pdf_info_dialog"),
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
                            text = "PdfRenderer Telemetry",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        GlassIconButton(
                            icon = Icons.Outlined.Close,
                            contentDescription = "Close details",
                            onClick = { showInfoDialog = false },
                            size = 36.dp,
                        )
                    }
                    HorizontalDivider(color = extras.outlineVariant.copy(alpha = 0.6f))
                    InfoDetailRow("Document", file.name)
                    InfoDetailRow("Fidelity", "Full Fidelity (PdfRenderer)")
                    InfoDetailRow("Pages", "$currentPageOneBased / $totalPages")
                    InfoDetailRow("Fit Mode", fitMode.fullLabel)
                    val residentList = sessionState.cachedPageNumbersOneBased.joinToString(", ")
                    InfoDetailRow(
                        "Resident in RAM",
                        "${sessionState.bitmaps.size}p [$residentList]",
                    )
                    InfoDetailRow(
                        "Bitmap Memory",
                        FileRepository.formatBytes(sessionState.cachedMemoryBytes),
                    )
                    InfoDetailRow("Last Page Raster", "${sessionState.lastRenderMs} ms")
                    InfoDetailRow("Eviction Policy", "n-1 .. n+1 (max 5)")
                }
            }
        }

        // Frosted Haze Glass Password Prompt Dialog for encrypted PDFs
        val passwordPrompt = sessionState.passwordPrompt
        AnimatedVisibility(
            visible = passwordPrompt != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (passwordPrompt != null) {
                val activeError = localPasswordError ?: passwordPrompt.errorMessage
                val submitPassword = {
                    if (!passwordPrompt.isSubmitting) {
                        if (passwordInput.isEmpty()) {
                            localPasswordError = "Enter a password to unlock this PDF."
                        } else {
                            localPasswordError = null
                            session.unlockWithPassword(passwordInput)
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = if (extras.isDark) 0.45f else 0.22f))
                        .imePadding()
                        .padding(start = 20.dp, end = 20.dp, top = 88.dp, bottom = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    GlassDialog(
                        hazeState = pdfHazeState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 420.dp)
                            .testTag("pdf_password_dialog"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Password Protected",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = file.name,
                                        style = MonoSmallStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            Text(
                                text = "Enter the document password to decrypt and render this PDF locally.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            OutlinedTextField(
                                value = passwordInput,
                                onValueChange = { next ->
                                    passwordInput = next
                                    if (localPasswordError != null) localPasswordError = null
                                    if (passwordPrompt.errorMessage != null) session.clearPasswordError()
                                },
                                label = { Text("PDF Password") },
                                singleLine = true,
                                enabled = !passwordPrompt.isSubmitting && passwordPrompt.supportsNativeUnlock,
                                isError = activeError != null,
                                visualTransformation = if (passwordVisible) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { passwordVisible = !passwordVisible },
                                        modifier = Modifier.testTag("pdf_password_visibility_toggle"),
                                    ) {
                                        Icon(
                                            imageVector = if (passwordVisible) {
                                                Icons.Outlined.VisibilityOff
                                            } else {
                                                Icons.Outlined.Visibility
                                            },
                                            contentDescription = if (passwordVisible) {
                                                "Hide password"
                                            } else {
                                                "Show password"
                                            },
                                        )
                                    }
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done,
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { submitPassword() },
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pdf_password_input"),
                            )

                            if (activeError != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f))
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                        .testTag("pdf_password_error"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = activeError,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedButton(
                                    onClick = onBack,
                                    enabled = !passwordPrompt.isSubmitting,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, extras.outlineVariant.copy(alpha = 0.7f)),
                                    modifier = Modifier.testTag("pdf_password_cancel_button"),
                                ) {
                                    Text("Cancel")
                                }
                                Button(
                                    onClick = submitPassword,
                                    enabled = !passwordPrompt.isSubmitting && passwordPrompt.supportsNativeUnlock,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("pdf_password_unlock_button"),
                                ) {
                                    if (passwordPrompt.isSubmitting) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Unlocking…")
                                    } else {
                                        Text("Unlock")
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

@Composable
fun InfoDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MonoSmallStyle,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
