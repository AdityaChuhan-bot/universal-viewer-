package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ThemeMode(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    SYSTEM("System"),
}

enum class AccentPreset(
    val displayName: String,
    val upperName: String,
    val swatchColor: Color,
    val borderHighlight: Color?,
    val prefersDark: Boolean,
    val lightPrimary: Color,
    val darkPrimary: Color,
) {
    GOLDEN_EMERALD(
        displayName = "Golden Emerald",
        upperName = "GOLDEN EMERALD",
        swatchColor = GoldenEmerald,
        borderHighlight = GoldenEmeraldGold,
        prefersDark = false,
        lightPrimary = LightPrimary, // preserves canonical Stitch navy primary on initial light view while swatch displays Golden Emerald
        darkPrimary = Color(0xFF6EE7B7),
    ),
    MIDNIGHT_EMERALD(
        displayName = "Midnight Emerald",
        upperName = "MIDNIGHT EMERALD",
        swatchColor = MidnightEmerald,
        borderHighlight = null,
        prefersDark = true,
        lightPrimary = Color(0xFF065F46),
        darkPrimary = Color(0xFF6EE7B7),
    ),
    NAVY_NIGHT(
        displayName = "Navy Night",
        upperName = "NAVY NIGHT",
        swatchColor = NavyNight,
        borderHighlight = null,
        prefersDark = true,
        lightPrimary = Color(0xFF00376F),
        darkPrimary = DarkPrimary,
    ),
    GLACIER_WHITE(
        displayName = "Glacier White",
        upperName = "GLACIER WHITE",
        swatchColor = GlacierWhite,
        borderHighlight = LightOutlineVariant,
        prefersDark = false,
        lightPrimary = Color(0xFF00376F),
        darkPrimary = Color(0xFFA8C8FF),
    ),
    GARDEN_GREEN(
        displayName = "Garden Green",
        upperName = "GARDEN GREEN",
        swatchColor = GardenGreen,
        borderHighlight = null,
        prefersDark = false,
        lightPrimary = Color(0xFF15803D),
        darkPrimary = Color(0xFF86EFAC),
    ),
    CLEAR_SKY_BLUE(
        displayName = "Clear Sky Blue",
        upperName = "CLEAR SKY BLUE",
        swatchColor = ClearSkyBlue,
        borderHighlight = null,
        prefersDark = false,
        lightPrimary = Color(0xFF0369A1),
        darkPrimary = Color(0xFF7DD3FC),
    ),
}

enum class SurfaceMaterial(val displayName: String, val upperName: String, val summaryName: String) {
    LIQUID_GLASS("Liquid Glass", "LIQUID GLASS", "GLASS"),
    SUBTLE_TINT("Subtle Tint", "SUBTLE TINT", "SUBTLE TINT"),
    SOLID("Solid", "SOLID", "SOLID"),
}

@Immutable
data class UniversalThemeExtras(
    val isDark: Boolean,
    val surfaceMaterial: SurfaceMaterial,
    val accentPreset: AccentPreset,
    val surfaceBright: Color,
    val surfaceContainerLowest: Color,
    val surfaceContainerLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val outlineVariant: Color,
    val fidelityFull: Color,
    val fidelityFullContainer: Color,
    val onFidelityFullContainer: Color,
    val fidelityPartial: Color,
    val fidelityPartialContainer: Color,
    val onFidelityPartialContainer: Color,
    val fidelityBasic: Color,
    val fidelityBasicContainer: Color,
    val onFidelityBasicContainer: Color,
    val fidelityUnsupported: Color,
    val fidelityUnsupportedContainer: Color,
    val onFidelityUnsupportedContainer: Color,
    val glassSpecular: Color,
    val glassShadowAlpha: Float,
)

private val DefaultExtras = UniversalThemeExtras(
    isDark = false,
    surfaceMaterial = SurfaceMaterial.LIQUID_GLASS,
    accentPreset = AccentPreset.GOLDEN_EMERALD,
    surfaceBright = LightSurfaceBright,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    outlineVariant = LightOutlineVariant,
    fidelityFull = LightFidelityFull,
    fidelityFullContainer = LightFidelityFullContainer,
    onFidelityFullContainer = LightOnFidelityFullContainer,
    fidelityPartial = LightFidelityPartial,
    fidelityPartialContainer = LightFidelityPartialContainer,
    onFidelityPartialContainer = LightOnFidelityPartialContainer,
    fidelityBasic = LightFidelityBasic,
    fidelityBasicContainer = LightFidelityBasicContainer,
    onFidelityBasicContainer = LightOnFidelityBasicContainer,
    fidelityUnsupported = LightFidelityUnsupported,
    fidelityUnsupportedContainer = LightFidelityUnsupportedContainer,
    onFidelityUnsupportedContainer = LightOnFidelityUnsupportedContainer,
    glassSpecular = Color.White.copy(alpha = 0.7f),
    glassShadowAlpha = 0.08f,
)

val LocalUniversalExtras = staticCompositionLocalOf { DefaultExtras }

object UniversalTheme {
    val extras: UniversalThemeExtras
        @Composable get() = LocalUniversalExtras.current
}

val UniversalShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

@Composable
fun UniversalViewerTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    accentPreset: AccentPreset = AccentPreset.GOLDEN_EMERALD,
    surfaceMaterial: SurfaceMaterial = SurfaceMaterial.LIQUID_GLASS,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemDark
    }

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = accentPreset.darkPrimary,
            onPrimary = DarkOnPrimary,
            primaryContainer = DarkPrimaryContainer,
            onPrimaryContainer = DarkOnPrimaryContainer,
            secondary = DarkSecondary,
            onSecondary = DarkOnSecondary,
            secondaryContainer = DarkSecondaryContainer,
            onSecondaryContainer = DarkOnSecondaryContainer,
            tertiary = DarkTertiary,
            onTertiary = DarkOnTertiary,
            tertiaryContainer = DarkTertiaryContainer,
            onTertiaryContainer = DarkOnTertiaryContainer,
            error = DarkError,
            onError = DarkOnError,
            errorContainer = DarkErrorContainer,
            onErrorContainer = DarkOnErrorContainer,
            background = DarkBackground,
            onBackground = DarkOnBackground,
            surface = DarkSurface,
            onSurface = DarkOnSurface,
            surfaceVariant = DarkSurfaceVariant,
            onSurfaceVariant = DarkOnSurfaceVariant,
            outline = DarkOutline,
            outlineVariant = DarkOutlineVariant,
            inverseSurface = DarkInverseSurface,
            inverseOnSurface = DarkInverseOnSurface,
            inversePrimary = DarkInversePrimary,
        )
    } else {
        lightColorScheme(
            primary = accentPreset.lightPrimary,
            onPrimary = LightOnPrimary,
            primaryContainer = LightPrimaryContainer,
            onPrimaryContainer = LightOnPrimaryContainer,
            secondary = LightSecondary,
            onSecondary = LightOnSecondary,
            secondaryContainer = LightSecondaryContainer,
            onSecondaryContainer = LightOnSecondaryContainer,
            tertiary = LightTertiary,
            onTertiary = LightOnTertiary,
            tertiaryContainer = LightTertiaryContainer,
            onTertiaryContainer = LightOnTertiaryContainer,
            error = LightError,
            onError = LightOnError,
            errorContainer = LightErrorContainer,
            onErrorContainer = LightOnErrorContainer,
            background = LightBackground,
            onBackground = LightOnBackground,
            surface = LightSurface,
            onSurface = LightOnSurface,
            surfaceVariant = LightSurfaceVariant,
            onSurfaceVariant = LightOnSurfaceVariant,
            outline = LightOutline,
            outlineVariant = LightOutlineVariant,
            inverseSurface = LightInverseSurface,
            inverseOnSurface = LightInverseOnSurface,
            inversePrimary = LightInversePrimary,
        )
    }

    val extras = if (isDark) {
        UniversalThemeExtras(
            isDark = true,
            surfaceMaterial = surfaceMaterial,
            accentPreset = accentPreset,
            surfaceBright = DarkSurfaceBright,
            surfaceContainerLowest = DarkSurfaceContainerLowest,
            surfaceContainerLow = DarkSurfaceContainerLow,
            surfaceContainer = DarkSurfaceContainer,
            surfaceContainerHigh = DarkSurfaceContainerHigh,
            surfaceContainerHighest = DarkSurfaceContainerHighest,
            outlineVariant = DarkOutlineVariant,
            fidelityFull = DarkFidelityFull,
            fidelityFullContainer = DarkFidelityFullContainer,
            onFidelityFullContainer = DarkOnFidelityFullContainer,
            fidelityPartial = DarkFidelityPartial,
            fidelityPartialContainer = DarkFidelityPartialContainer,
            onFidelityPartialContainer = DarkOnFidelityPartialContainer,
            fidelityBasic = DarkFidelityBasic,
            fidelityBasicContainer = DarkFidelityBasicContainer,
            onFidelityBasicContainer = DarkOnFidelityBasicContainer,
            fidelityUnsupported = DarkFidelityUnsupported,
            fidelityUnsupportedContainer = DarkFidelityUnsupportedContainer,
            onFidelityUnsupportedContainer = DarkOnFidelityUnsupportedContainer,
            glassSpecular = Color.White.copy(alpha = 0.12f),
            glassShadowAlpha = 0.35f,
        )
    } else {
        DefaultExtras.copy(
            surfaceMaterial = surfaceMaterial,
            accentPreset = accentPreset,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !isDark
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    CompositionLocalProvider(LocalUniversalExtras provides extras) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = UniversalTypography,
            shapes = UniversalShapes,
            content = content,
        )
    }
}
