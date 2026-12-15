package com.example.ui.screens

import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.data.FileRepository
import com.example.engine.DecodedImageResult
import com.example.engine.ImageDecodeEngine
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
fun ImageViewerScreen(
    file: ViewerFileItem,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val extras = UniversalTheme.extras
    val imageHazeState = remember { HazeState() }

    var isLoading by remember(file.id) { mutableStateOf(true) }
    var decoded by remember(file.id) { mutableStateOf<DecodedImageResult?>(null) }
    var errorMessage by remember(file.id) { mutableStateOf<String?>(null) }

    var scale by remember(file.id) { mutableFloatStateOf(1f) }
    var offset by remember(file.id) { mutableStateOf(Offset.Zero) }
    var rotationDegrees by remember(file.id) { mutableFloatStateOf(0f) }
    var isFullscreen by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }

    LaunchedEffect(file.id, file.uriString, file.localFilePath) {
        isLoading = true
        errorMessage = null
        decoded = null
        try {
            decoded = ImageDecodeEngine.decode(
                context = context.applicationContext,
                uriString = file.uriString,
                localFilePath = file.localFilePath,
                extension = file.extension,
            )
        } catch (e: Throwable) {
            errorMessage = e.localizedMessage ?: "Unable to decode this image."
        } finally {
            isLoading = false
        }
    }

    DisposableEffect(file.id) {
        onDispose {
            decoded = null
        }
    }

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

    val canvasBg = if (extras.isDark) Color(0xFF090B0E) else Color(0xFF14181F)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBg),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(imageHazeState)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            if (showInfo) showInfo = false
                            else isFullscreen = !isFullscreen
                        },
                        onDoubleTap = {
                            if (scale > 1.2f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2.5f
                            }
                        },
                    )
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 5f)
                        scale = nextScale
                        if (nextScale > 1.02f) {
                            val maxPan = 900f * (nextScale - 1f)
                            offset = Offset(
                                x = (offset.x + pan.x).coerceIn(-maxPan, maxPan),
                                y = (offset.y + pan.y).coerceIn(-maxPan, maxPan),
                            )
                        } else {
                            offset = Offset.Zero
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            when {
                isLoading -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Decoding ${file.extension}…",
                            style = MonoSmallStyle,
                            color = Color.White.copy(alpha = 0.78f),
                        )
                    }
                }

                errorMessage != null -> {
                    GlassCard(
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .padding(24.dp)
                            .testTag("image_error_card"),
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
                                text = "Unable to open image",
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

                decoded != null -> {
                    val result = decoded!!
                    Image(
                        bitmap = result.bitmap.asImageBitmap(),
                        contentDescription = file.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                                rotationZ = rotationDegrees
                            }
                            .testTag("image_viewer_canvas"),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = !isFullscreen,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            val dimSuffix = decoded?.let { " · ${it.originalWidth}×${it.originalHeight}" }.orEmpty()
            GlassHeader(
                title = file.name,
                subtitle = "${file.sizeLabel}$dimSuffix",
                leadingIcon = Icons.AutoMirrored.Outlined.ArrowBack,
                onBackClick = onBack,
                backContentDescription = "Back",
                badgeContent = {
                    GlassFidelityBadge(
                        fidelity = if (errorMessage != null) FidelityLevel.EXCLUDED else file.fidelity,
                        compact = true,
                    )
                },
                hazeState = imageHazeState,
                actions = {
                    GlassIconButton(
                        icon = if (isFullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                        contentDescription = "Toggle fullscreen",
                        onClick = { isFullscreen = !isFullscreen },
                        size = 40.dp,
                        modifier = Modifier.testTag("image_fullscreen_toggle"),
                    )
                    GlassIconButton(
                        icon = Icons.Outlined.Info,
                        contentDescription = "Image details",
                        onClick = { showInfo = !showInfo },
                        size = 40.dp,
                        modifier = Modifier.testTag("image_info_button"),
                    )
                },
            )
        }

        AnimatedVisibility(
            visible = !isFullscreen && decoded != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            GlassCard(
                shape = RoundedCornerShape(20.dp),
                elevated = true,
                hazeState = imageHazeState,
                modifier = Modifier.widthIn(max = 360.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${(scale * 100f).roundToInt()}%",
                        style = MonoSmallStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassIconButton(
                            icon = Icons.AutoMirrored.Outlined.RotateRight,
                            contentDescription = "Rotate 90 degrees",
                            onClick = { rotationDegrees = (rotationDegrees + 90f) % 360f },
                            size = 40.dp,
                            modifier = Modifier.testTag("image_rotate_button"),
                        )
                        GlassIconButton(
                            icon = Icons.Outlined.CenterFocusStrong,
                            contentDescription = "Reset zoom and rotation",
                            onClick = {
                                scale = 1f
                                offset = Offset.Zero
                                rotationDegrees = 0f
                            },
                            size = 40.dp,
                            modifier = Modifier.testTag("image_reset_button"),
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showInfo && decoded != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 20.dp),
        ) {
            val result = decoded
            if (result != null) {
                GlassDialog(
                    hazeState = imageHazeState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 400.dp)
                        .testTag("image_info_dialog"),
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
                                text = "Image Properties",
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
                        InfoDetailRow("Name", file.name)
                        InfoDetailRow("Format", file.extension.uppercase())
                        InfoDetailRow("Original Size", "${result.originalWidth} × ${result.originalHeight}")
                        InfoDetailRow("Decoded Buffer", "${result.decodedWidth} × ${result.decodedHeight}")
                        InfoDetailRow("Bitmap RAM", FileRepository.formatBytes(result.memoryBytes))
                        InfoDetailRow("File Size", file.sizeLabel)
                    }
                }
            }
        }
    }
}
