package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.FidelityLevel
import com.example.ui.theme.MonoSmallStyle
import com.example.ui.theme.SurfaceMaterial
import com.example.ui.theme.UniversalTheme
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource

/**
 * Ambient backdrop HazeState captured from the root LiquidGlassBackdrop.
 * Used by in-flow cards and dialogs so they blur the ambient canvas without self-capturing.
 */
val LocalBackdropHazeState = staticCompositionLocalOf<HazeState?> { null }

/**
 * Foreground content HazeState captured from scrollable screen content (LazyColumn, PDF canvas).
 * Used by floating overlays: top toolbars, floating bottom nav, PDF dual-dock, toasters, and dialogs.
 */
val LocalContentHazeState = staticCompositionLocalOf<HazeState?> { null }

/**
 * Subtle Stitch-palette ambient backdrop rendered behind all screens as a Haze source.
 * Gives frosted cards genuine hardware-accelerated glass refraction and tonal depth.
 */
@Composable
fun LiquidGlassBackdrop(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val extras = UniversalTheme.extras
    val bgColor = MaterialTheme.colorScheme.background
    val primaryAccent = MaterialTheme.colorScheme.primary
    val swatchAccent = extras.accentPreset.swatchColor
    val secondaryContainer = MaterialTheme.colorScheme.secondaryContainer

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .hazeSource(state = hazeState),
    ) {
        val topOrbAlpha = if (extras.isDark) 0.24f else 0.16f
        val midOrbAlpha = if (extras.isDark) 0.18f else 0.14f
        val botOrbAlpha = if (extras.isDark) 0.20f else 0.15f

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primaryAccent.copy(alpha = topOrbAlpha),
                    Color.Transparent,
                ),
                center = Offset(size.width * 0.15f, size.height * 0.10f),
                radius = size.width * 0.85f,
            ),
            radius = size.width * 0.85f,
            center = Offset(size.width * 0.15f, size.height * 0.10f),
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    swatchAccent.copy(alpha = midOrbAlpha),
                    Color.Transparent,
                ),
                center = Offset(size.width * 0.88f, size.height * 0.42f),
                radius = size.width * 0.75f,
            ),
            radius = size.width * 0.75f,
            center = Offset(size.width * 0.88f, size.height * 0.42f),
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    secondaryContainer.copy(alpha = botOrbAlpha),
                    Color.Transparent,
                ),
                center = Offset(size.width * 0.30f, size.height * 0.86f),
                radius = size.width * 0.80f,
            ),
            radius = size.width * 0.80f,
            center = Offset(size.width * 0.30f, size.height * 0.86f),
        )
    }
}

@Composable
fun rememberGlassHazeStyle(elevated: Boolean = false): HazeStyle {
    val extras = UniversalTheme.extras
    val baseBg = if (extras.isDark) extras.surfaceContainer else extras.surfaceContainerLowest
    val tintAlpha = when (extras.surfaceMaterial) {
        SurfaceMaterial.LIQUID_GLASS -> if (elevated) {
            if (extras.isDark) 0.70f else 0.80f
        } else {
            if (extras.isDark) 0.62f else 0.85f
        }
        SurfaceMaterial.SUBTLE_TINT -> if (extras.isDark) 0.82f else 0.84f
        SurfaceMaterial.SOLID -> 1.0f
    }
    val blurRadius = when (extras.surfaceMaterial) {
        SurfaceMaterial.LIQUID_GLASS -> if (elevated) 22.dp else 12.dp
        SurfaceMaterial.SUBTLE_TINT -> 12.dp
        SurfaceMaterial.SOLID -> 0.dp
    }
    val tintColor = when {
        extras.surfaceMaterial == SurfaceMaterial.SUBTLE_TINT && !extras.isDark ->
            Color(0xFFF1F5FD).copy(alpha = tintAlpha)
        else -> baseBg.copy(alpha = tintAlpha)
    }

    return HazeStyle(
        backgroundColor = baseBg,
        tint = HazeTint(color = tintColor),
        blurRadius = blurRadius,
        noiseFactor = if (extras.surfaceMaterial == SurfaceMaterial.LIQUID_GLASS) 0.018f else 0f,
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    elevated: Boolean = false,
    hazeState: HazeState? = LocalBackdropHazeState.current,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val extras = UniversalTheme.extras
    val useHaze = hazeState != null && extras.surfaceMaterial != SurfaceMaterial.SOLID
    val hazeStyle = rememberGlassHazeStyle(elevated = elevated)
    val solidBg = if (extras.isDark) extras.surfaceContainer else extras.surfaceContainerLowest
    val borderColor = extras.outlineVariant.copy(alpha = 0.7f)
    val liquid = extras.surfaceMaterial == SurfaceMaterial.LIQUID_GLASS
    // GlassCard's light rim wraps the whole shape instead of a flat top stroke.
    val rim = if (liquid) {
        Modifier.border(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (extras.isDark) 0.45f else 0.95f),
                    extras.outlineVariant.copy(alpha = 0.52f),
                    Color.White.copy(alpha = if (extras.isDark) 0.16f else 0.70f),
                ),
            ),
            shape = shape,
        )
    } else Modifier

    val hazeModifier = if (useHaze) {
        Modifier
            .clip(shape)
            .hazeEffect(state = hazeState, style = hazeStyle)
    } else {
        Modifier.clip(shape)
    }

    val clickableModifier = if (onClick != null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier
    }

    Surface(
        modifier = modifier
            .shadow(
                elevation = if (extras.surfaceMaterial == SurfaceMaterial.SOLID) 2.dp else if (elevated) 8.dp else 4.dp,
                shape = shape,
                ambientColor = Color(0xFF0F172A).copy(alpha = extras.glassShadowAlpha),
                spotColor = Color(0xFF0F172A).copy(alpha = extras.glassShadowAlpha),
            )
            .then(hazeModifier)
            .then(clickableModifier)
            .then(rim),
        shape = shape,
        color = if (useHaze) Color.Transparent else solidBg,
        border = if (liquid) null else BorderStroke(1.dp, borderColor),
    ) {
        Column(content = content)
    }
}

@Composable
fun GlassDialog(
    modifier: Modifier = Modifier,
    hazeState: HazeState? = LocalContentHazeState.current ?: LocalBackdropHazeState.current,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassCard(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        elevated = true,
        hazeState = hazeState,
        content = content,
    )
}

@Composable
fun GlassHeader(
    title: String,
    subtitle: String,
    leadingIcon: ImageVector? = null,
    onBackClick: (() -> Unit)? = null,
    backContentDescription: String = "Back",
    badgeContent: (@Composable () -> Unit)? = null,
    hazeState: HazeState? = LocalContentHazeState.current ?: LocalBackdropHazeState.current,
    actions: @Composable RowScope.() -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val extras = UniversalTheme.extras
    val useHaze = hazeState != null && extras.surfaceMaterial != SurfaceMaterial.SOLID
    val hazeStyle = rememberGlassHazeStyle(elevated = true)
    val solidBg = if (extras.isDark) extras.surfaceContainer else extras.surfaceContainerLowest

    val hazeModifier = if (useHaze) {
        Modifier.hazeEffect(state = hazeState, style = hazeStyle)
    } else {
        Modifier
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(hazeModifier),
        color = if (useHaze) Color.Transparent else solidBg,
        shadowElevation = if (useHaze) 0.dp else 2.dp,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (onBackClick != null && leadingIcon != null) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onBackClick)
                                .testTag("header_back_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = leadingIcon,
                                contentDescription = backContentDescription,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    } else if (leadingIcon != null) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = leadingIcon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (badgeContent != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 2.dp),
                            ) {
                                badgeContent()
                                Text(
                                    text = subtitle,
                                    style = MonoSmallStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            Text(
                                text = subtitle,
                                style = MonoSmallStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    content = actions,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(extras.outlineVariant.copy(alpha = 0.7f)),
            )
        }
    }
}

@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    val extras = UniversalTheme.extras
    val liquid = extras.surfaceMaterial == SurfaceMaterial.LIQUID_GLASS
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (liquid && pressed) 1.08f else 1f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 247f),
        label = "glass button swell",
    )
    Box(
        modifier = modifier
            .size(size)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(interactionSource = interaction, indication = androidx.compose.foundation.LocalIndication.current, onClick = onClick, role = Role.Button),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(size.coerceAtLeast(32.dp) * 0.82f)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(RoundedCornerShape(50))
                .then(if (liquid) Modifier.background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = if (extras.isDark) 0.17f else 0.76f),
                            Color.White.copy(alpha = if (extras.isDark) 0.03f else 0.26f)),
                    ),
                ).border(1.dp, extras.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(50)) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

@Composable
fun GlassFidelityBadge(
    fidelity: FidelityLevel,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val extras = UniversalTheme.extras
    val (bg, fg, icon, label) = when (fidelity) {
        FidelityLevel.FULL -> Quad(
            extras.fidelityFullContainer,
            extras.onFidelityFullContainer,
            Icons.Outlined.CheckCircle,
            "Full Fidelity",
        )
        FidelityLevel.PARTIAL -> Quad(
            extras.fidelityPartialContainer,
            extras.onFidelityPartialContainer,
            Icons.Outlined.WarningAmber,
            "Partial Fidelity",
        )
        FidelityLevel.BASIC -> Quad(
            extras.fidelityBasicContainer,
            extras.onFidelityBasicContainer,
            Icons.Outlined.Visibility,
            "Basic Preview",
        )
        FidelityLevel.EXCLUDED -> Quad(
            extras.fidelityUnsupportedContainer,
            extras.onFidelityUnsupportedContainer,
            Icons.Outlined.Block,
            "Unsupported",
        )
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(
                horizontal = if (compact) 6.dp else 8.dp,
                vertical = if (compact) 2.dp else 4.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(if (compact) 12.dp else 14.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1,
        )
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

enum class TopLevelTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    HOME("home", "Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    BROWSE("browse", "Browse", Icons.Filled.FolderOpen, Icons.Outlined.FolderOpen, "nav_browse"),
    RECENT("recent", "Recent", Icons.Filled.Schedule, Icons.Outlined.Schedule, "nav_recent"),
    SETTINGS("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings"),
}

@Composable
fun FloatingGlassBottomNav(
    currentTab: TopLevelTab,
    hazeState: HazeState?,
    onSelectTab: (TopLevelTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            shape = RoundedCornerShape(32.dp),
            elevated = true,
            hazeState = hazeState,
        ) {
            GlassLensRow(
                count = TopLevelTab.entries.size,
                selectedIndex = currentTab.ordinal,
                onDragSelect = { onSelectTab(TopLevelTab.entries[it]) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .testTag("glass_bottom_nav"),
            ) { glassEnabled ->
                TopLevelTab.entries.forEach { tab ->
                    val selected = tab == currentTab
                    val tint = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .then(if (!glassEnabled && selected) Modifier.background(UniversalTheme.extras.surfaceContainerHigh) else Modifier)
                            .selectable(selected = selected, role = Role.Tab, onClick = { onSelectTab(tab) })
                            .testTag(tab.testTag),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = tab.label,
                            tint = tint,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = tint,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
