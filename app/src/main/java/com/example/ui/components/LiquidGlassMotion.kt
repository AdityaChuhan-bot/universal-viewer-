package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.theme.SurfaceMaterial
import com.example.ui.theme.UniversalTheme
import kotlin.math.roundToInt

/**
 * Native adaptation of Liquid Glass's GlassTabBar / GlassTabs travel behavior.
 * The source uses response=0.4s, damping=0.85 for settle, and 0.2s for drag.
 * Haze handles background frost; this is a glass lens overlay, not a WebGL renderer.
 * Source: https://github.com/AdityaChuhan-bot/liquid-glass (see third-party notice).
 */
@Composable
internal fun GlassLensRow(
    count: Int,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    onDragSelect: ((Int) -> Unit)? = null,
    content: @Composable RowScope.(glassEnabled: Boolean) -> Unit,
) {
    require(count > 0)
    val extras = UniversalTheme.extras
    val glassEnabled = extras.surfaceMaterial == SurfaceMaterial.LIQUID_GLASS
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val onSelect by rememberUpdatedState(onDragSelect)
    var dragPosition by remember(glassEnabled, count) { mutableStateOf<Float?>(null) }

    val position by animateFloatAsState(
        targetValue = dragPosition ?: selectedIndex.coerceIn(0, count - 1).toFloat(),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = if (dragPosition != null) 987f else 247f),
        label = "glass lens travel",
    )
    val lift by animateFloatAsState(
        targetValue = if (dragPosition != null) 1f else 0f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 632f),
        label = "glass lens lift",
    )

    val dragModifier = if (glassEnabled && onDragSelect != null) {
        Modifier.pointerInput(count, rtl) {
            fun positionAt(x: Float): Float {
                val logical = if (rtl) size.width - x else x
                return (logical / (size.width.toFloat().coerceAtLeast(1f) / count) - 0.5f)
                    .coerceIn(0f, (count - 1).toFloat())
            }
            detectHorizontalDragGestures(
                onDragStart = { dragPosition = positionAt(it.x) },
                onDragEnd = {
                    val destination = dragPosition?.roundToInt()?.coerceIn(0, count - 1)
                    dragPosition = null
                    destination?.let { onSelect?.invoke(it) }
                },
                onDragCancel = { dragPosition = null },
            ) { change, _ ->
                dragPosition = positionAt(change.position.x)
                change.consume()
            }
        }
    } else Modifier

    val lensModifier = if (glassEnabled) Modifier.drawWithContent {
        val slot = size.width / count
        val physical = if (rtl) (count - 1) - position else position
        val inset = 3.dp.toPx()
        val liftAmount = lift.coerceIn(0f, 1f)
        val vertical = (5.dp.toPx() - 3.dp.toPx() * liftAmount).coerceAtLeast(1f)
        val width = (slot - 2 * inset).coerceAtLeast(0f)
        val height = (size.height - 2 * vertical).coerceAtLeast(0f)
        if (width > 2 && height > 2) {
            val left = physical.coerceIn(0f, (count - 1).toFloat()) * slot + inset
            val radius = CornerRadius(minOf(width, height) / 2)
            val top = Offset(left, vertical)
            val dims = Size(width, height)
            val face = if (extras.isDark) {
                listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.07f))
            } else {
                listOf(Color.White.copy(alpha = 0.94f), Color.White.copy(alpha = 0.46f))
            }
            drawRoundRect(
                brush = Brush.verticalGradient(face, vertical, vertical + height),
                topLeft = top, size = dims, cornerRadius = radius,
            )
            drawRoundRect(
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = if (extras.isDark) 0.48f else 0.95f),
                        extras.outlineVariant.copy(alpha = if (extras.isDark) 0.45f else 0.65f)),
                    vertical, vertical + height,
                ),
                topLeft = top, size = dims, cornerRadius = radius,
                style = Stroke(width = 1.dp.toPx()),
            )
        }
        drawContent()
    } else Modifier

    Row(modifier = modifier.selectableGroup().then(dragModifier).then(lensModifier)) {
        content(glassEnabled)
    }
}
