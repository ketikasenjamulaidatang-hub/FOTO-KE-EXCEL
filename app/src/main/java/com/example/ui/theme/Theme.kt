package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.model.ThemeAccent
import com.example.model.ThemeMode

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

fun ThemeAccent.swatchColor(): Color = when (this) {
    ThemeAccent.OCEAN -> OceanPrimary
    ThemeAccent.EMERALD -> EmeraldPrimary
    ThemeAccent.SUNSET -> SunsetPrimary
    ThemeAccent.VIOLET -> VioletPrimary
    ThemeAccent.CRIMSON -> CrimsonPrimary
}

fun ThemeAccent.scrimColor(): Color = when (this) {
    ThemeAccent.OCEAN -> Color(0xEB0B2D48)
    ThemeAccent.EMERALD -> Color(0xE80A3325)
    ThemeAccent.SUNSET -> Color(0xE8461E04)
    ThemeAccent.VIOLET -> Color(0xE824154A)
    ThemeAccent.CRIMSON -> Color(0xE8451016)
}

private fun buildLightScheme(accent: ThemeAccent): ColorScheme = when (accent) {
    ThemeAccent.OCEAN -> lightColorScheme(
        primary = OceanPrimary,
        onPrimary = Color.White,
        primaryContainer = OceanPrimaryContainer,
        onPrimaryContainer = OceanOnPrimaryContainer,
        secondary = OceanSecondary,
        onSecondary = Color.White,
        secondaryContainer = OceanSecondaryContainer,
        onSecondaryContainer = OceanOnSecondaryContainer,
        tertiary = AmberTertiary,
        onTertiary = AmberOnTertiary,
        tertiaryContainer = AmberTertiaryContainer,
        onTertiaryContainer = AmberOnTertiaryContainer,
        error = ErrorLight,
        onError = OnErrorLight,
        errorContainer = ErrorContainerLight,
        onErrorContainer = OnErrorContainerLight,
        background = BackgroundLight,
        onBackground = OnBackgroundLight,
        surface = SurfaceLight,
        onSurface = OnSurfaceLight,
        surfaceVariant = SurfaceVariantLight,
        onSurfaceVariant = OnSurfaceVariantLight,
        outline = OutlineLight,
        outlineVariant = OutlineVariantLight,
        surfaceContainerLow = SurfaceContainerLowLight,
        surfaceContainer = SurfaceContainerLight,
        surfaceContainerHigh = SurfaceContainerHighLight,
    )
    ThemeAccent.EMERALD -> lightColorScheme(
        primary = EmeraldPrimary,
        onPrimary = EmeraldOnPrimary,
        primaryContainer = EmeraldPrimaryContainer,
        onPrimaryContainer = EmeraldOnPrimaryContainer,
        secondary = SlateSecondary,
        onSecondary = SlateOnSecondary,
        secondaryContainer = SlateSecondaryContainer,
        onSecondaryContainer = SlateOnSecondaryContainer,
        tertiary = AmberTertiary,
        onTertiary = AmberOnTertiary,
        tertiaryContainer = AmberTertiaryContainer,
        onTertiaryContainer = AmberOnTertiaryContainer,
        error = ErrorLight,
        onError = OnErrorLight,
        errorContainer = ErrorContainerLight,
        onErrorContainer = OnErrorContainerLight,
        background = Color(0xFFF3F6F4),
        onBackground = Color(0xFF151D19),
        surface = SurfaceLight,
        onSurface = Color(0xFF151D19),
        surfaceVariant = Color(0xFFE3EAE6),
        onSurfaceVariant = Color(0xFF3F4E47),
        outline = Color(0xFF6F7E76),
        outlineVariant = Color(0xFFCFD8D3),
        surfaceContainerLow = Color(0xFFF8FAF9),
        surfaceContainer = Color(0xFFEDF2EF),
        surfaceContainerHigh = Color(0xFFE6ECE9),
    )
    ThemeAccent.SUNSET -> lightColorScheme(
        primary = SunsetPrimary,
        onPrimary = Color.White,
        primaryContainer = SunsetPrimaryContainer,
        onPrimaryContainer = SunsetOnPrimaryContainer,
        secondary = SunsetSecondary,
        onSecondary = Color.White,
        secondaryContainer = SunsetSecondaryContainer,
        onSecondaryContainer = SunsetOnSecondaryContainer,
        tertiary = Color(0xFF0E7490),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFCFFAFE),
        onTertiaryContainer = Color(0xFF083344),
        error = ErrorLight,
        onError = OnErrorLight,
        errorContainer = ErrorContainerLight,
        onErrorContainer = OnErrorContainerLight,
        background = Color(0xFFFAF6F2),
        onBackground = Color(0xFF1E1915),
        surface = SurfaceLight,
        onSurface = Color(0xFF1E1915),
        surfaceVariant = Color(0xFFF0E6DC),
        onSurfaceVariant = Color(0xFF53453B),
        outline = Color(0xFF837368),
        outlineVariant = Color(0xFFDDD1C7),
        surfaceContainerLow = Color(0xFFFCFAF8),
        surfaceContainer = Color(0xFFF4EDE6),
        surfaceContainerHigh = Color(0xFFECE2D9),
    )
    ThemeAccent.VIOLET -> lightColorScheme(
        primary = VioletPrimary,
        onPrimary = Color.White,
        primaryContainer = VioletPrimaryContainer,
        onPrimaryContainer = VioletOnPrimaryContainer,
        secondary = VioletSecondary,
        onSecondary = Color.White,
        secondaryContainer = VioletSecondaryContainer,
        onSecondaryContainer = VioletOnSecondaryContainer,
        tertiary = AmberTertiary,
        onTertiary = AmberOnTertiary,
        tertiaryContainer = AmberTertiaryContainer,
        onTertiaryContainer = AmberOnTertiaryContainer,
        error = ErrorLight,
        onError = OnErrorLight,
        errorContainer = ErrorContainerLight,
        onErrorContainer = OnErrorContainerLight,
        background = Color(0xFFF6F4FA),
        onBackground = Color(0xFF191622),
        surface = SurfaceLight,
        onSurface = Color(0xFF191622),
        surfaceVariant = Color(0xFFE8E3F2),
        onSurfaceVariant = Color(0xFF474059),
        outline = Color(0xFF776E8B),
        outlineVariant = Color(0xFFD5CEE3),
        surfaceContainerLow = Color(0xFFFAF8FC),
        surfaceContainer = Color(0xFFF0ECF7),
        surfaceContainerHigh = Color(0xFFE8E2F2),
    )
    ThemeAccent.CRIMSON -> lightColorScheme(
        primary = CrimsonPrimary,
        onPrimary = Color.White,
        primaryContainer = CrimsonPrimaryContainer,
        onPrimaryContainer = CrimsonOnPrimaryContainer,
        secondary = CrimsonSecondary,
        onSecondary = Color.White,
        secondaryContainer = CrimsonSecondaryContainer,
        onSecondaryContainer = CrimsonOnSecondaryContainer,
        tertiary = AmberTertiary,
        onTertiary = AmberOnTertiary,
        tertiaryContainer = AmberTertiaryContainer,
        onTertiaryContainer = AmberOnTertiaryContainer,
        error = Color(0xFF9E1C20),
        onError = Color.White,
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        background = Color(0xFFFAF5F5),
        onBackground = Color(0xFF201617),
        surface = SurfaceLight,
        onSurface = Color(0xFF201617),
        surfaceVariant = Color(0xFFF0E3E4),
        onSurfaceVariant = Color(0xFF524042),
        outline = Color(0xFF836F71),
        outlineVariant = Color(0xFFDCD0D1),
        surfaceContainerLow = Color(0xFFFCFAFA),
        surfaceContainer = Color(0xFFF5ECEC),
        surfaceContainerHigh = Color(0xFFEDE2E3),
    )
}

private fun buildDarkScheme(accent: ThemeAccent): ColorScheme = when (accent) {
    ThemeAccent.OCEAN -> darkColorScheme(
        primary = OceanPrimaryDark,
        onPrimary = OceanOnPrimaryDark,
        primaryContainer = OceanPrimaryContainerDark,
        onPrimaryContainer = OceanPrimaryContainer,
        secondary = OceanSecondaryDark,
        onSecondary = Color(0xFF003734),
        secondaryContainer = OceanSecondaryContainerDark,
        onSecondaryContainer = OceanSecondaryContainer,
        tertiary = AmberTertiaryDark,
        onTertiary = AmberOnTertiaryDark,
        tertiaryContainer = AmberTertiaryContainerDark,
        onTertiaryContainer = AmberTertiaryContainer,
        error = ErrorDark,
        onError = OnErrorDark,
        errorContainer = ErrorContainerDark,
        onErrorContainer = OnErrorContainerDark,
        background = BackgroundDark,
        onBackground = OnBackgroundDark,
        surface = SurfaceDark,
        onSurface = OnSurfaceDark,
        surfaceVariant = SurfaceVariantDark,
        onSurfaceVariant = OnSurfaceVariantDark,
        outline = OutlineDark,
        outlineVariant = OutlineVariantDark,
        surfaceContainerLow = SurfaceContainerLowDark,
        surfaceContainer = SurfaceContainerDark,
        surfaceContainerHigh = SurfaceContainerHighDark,
    )
    ThemeAccent.EMERALD -> darkColorScheme(
        primary = EmeraldPrimaryDark,
        onPrimary = EmeraldOnPrimaryDark,
        primaryContainer = EmeraldPrimaryContainerDark,
        onPrimaryContainer = EmeraldPrimaryContainer,
        secondary = SlateSecondaryDark,
        onSecondary = Color(0xFF00344A),
        secondaryContainer = SlateSecondaryContainerDark,
        onSecondaryContainer = SlateSecondaryContainer,
        tertiary = AmberTertiaryDark,
        onTertiary = AmberOnTertiaryDark,
        tertiaryContainer = AmberTertiaryContainerDark,
        onTertiaryContainer = AmberTertiaryContainer,
        error = ErrorDark,
        onError = OnErrorDark,
        errorContainer = ErrorContainerDark,
        onErrorContainer = OnErrorContainerDark,
        background = Color(0xFF0E1411),
        onBackground = Color(0xFFDEE4E0),
        surface = Color(0xFF141C18),
        onSurface = Color(0xFFDEE4E0),
        surfaceVariant = Color(0xFF3F4E47),
        onSurfaceVariant = Color(0xFFBECAC3),
        outline = Color(0xFF89958E),
        outlineVariant = Color(0xFF2D3833),
        surfaceContainerLow = Color(0xFF18221D),
        surfaceContainer = Color(0xFF1C2722),
        surfaceContainerHigh = Color(0xFF25322C),
    )
    ThemeAccent.SUNSET -> darkColorScheme(
        primary = SunsetPrimaryDark,
        onPrimary = SunsetOnPrimaryDark,
        primaryContainer = SunsetPrimaryContainerDark,
        onPrimaryContainer = SunsetPrimaryContainer,
        secondary = SunsetSecondaryDark,
        onSecondary = Color(0xFF102A43),
        secondaryContainer = SunsetSecondaryContainerDark,
        onSecondaryContainer = SunsetSecondaryContainer,
        tertiary = Color(0xFF67E8F9),
        onTertiary = Color(0xFF00363E),
        tertiaryContainer = Color(0xFF0E4F5C),
        onTertiaryContainer = Color(0xFFCFFAFE),
        error = ErrorDark,
        onError = OnErrorDark,
        errorContainer = ErrorContainerDark,
        onErrorContainer = OnErrorContainerDark,
        background = Color(0xFF16110E),
        onBackground = Color(0xFFECE2DA),
        surface = Color(0xFF1E1713),
        onSurface = Color(0xFFECE2DA),
        surfaceVariant = Color(0xFF473A32),
        onSurfaceVariant = Color(0xFFD2C3B8),
        outline = Color(0xFF968579),
        outlineVariant = Color(0xFF352B25),
        surfaceContainerLow = Color(0xFF231B16),
        surfaceContainer = Color(0xFF2A211B),
        surfaceContainerHigh = Color(0xFF352A23),
    )
    ThemeAccent.VIOLET -> darkColorScheme(
        primary = VioletPrimaryDark,
        onPrimary = VioletOnPrimaryDark,
        primaryContainer = VioletPrimaryContainerDark,
        onPrimaryContainer = VioletPrimaryContainer,
        secondary = VioletSecondaryDark,
        onSecondary = Color(0xFF00344A),
        secondaryContainer = VioletSecondaryContainerDark,
        onSecondaryContainer = VioletSecondaryContainer,
        tertiary = AmberTertiaryDark,
        onTertiary = AmberOnTertiaryDark,
        tertiaryContainer = AmberTertiaryContainerDark,
        onTertiaryContainer = AmberTertiaryContainer,
        error = ErrorDark,
        onError = OnErrorDark,
        errorContainer = ErrorContainerDark,
        onErrorContainer = OnErrorContainerDark,
        background = Color(0xFF110F18),
        onBackground = Color(0xFFE3DDF0),
        surface = Color(0xFF181422),
        onSurface = Color(0xFFE3DDF0),
        surfaceVariant = Color(0xFF3D364F),
        onSurfaceVariant = Color(0xFFC5BDD6),
        outline = Color(0xFF8C849E),
        outlineVariant = Color(0xFF2E283C),
        surfaceContainerLow = Color(0xFF1C1828),
        surfaceContainer = Color(0xFF221C30),
        surfaceContainerHigh = Color(0xFF2B243C),
    )
    ThemeAccent.CRIMSON -> darkColorScheme(
        primary = CrimsonPrimaryDark,
        onPrimary = CrimsonOnPrimaryDark,
        primaryContainer = CrimsonPrimaryContainerDark,
        onPrimaryContainer = CrimsonPrimaryContainer,
        secondary = CrimsonSecondaryDark,
        onSecondary = Color(0xFF172736),
        secondaryContainer = CrimsonSecondaryContainerDark,
        onSecondaryContainer = CrimsonSecondaryContainer,
        tertiary = AmberTertiaryDark,
        onTertiary = AmberOnTertiaryDark,
        tertiaryContainer = AmberTertiaryContainerDark,
        onTertiaryContainer = AmberTertiaryContainer,
        error = ErrorDark,
        onError = OnErrorDark,
        errorContainer = ErrorContainerDark,
        onErrorContainer = OnErrorContainerDark,
        background = Color(0xFF171011),
        onBackground = Color(0xFFECE0E1),
        surface = Color(0xFF1F1617),
        onSurface = Color(0xFFECE0E1),
        surfaceVariant = Color(0xFF473739),
        onSurfaceVariant = Color(0xFFD2C0C2),
        outline = Color(0xFF978486),
        outlineVariant = Color(0xFF36292B),
        surfaceContainerLow = Color(0xFF241A1B),
        surfaceContainer = Color(0xFF2B2021),
        surfaceContainerHigh = Color(0xFF36292B),
    )
}

@Composable
fun FotoTiangTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    themeAccent: ThemeAccent = ThemeAccent.OCEAN,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colorScheme = if (darkTheme) buildDarkScheme(themeAccent) else buildLightScheme(themeAccent)
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
