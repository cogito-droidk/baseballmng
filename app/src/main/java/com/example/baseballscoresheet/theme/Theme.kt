package com.example.baseballscoresheet.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.AppThemeColor

val LocalIsDarkTheme = staticCompositionLocalOf { false }
val LocalRefinedUi = staticCompositionLocalOf { false }

private val RefinedShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

private val RefinedTypography = Typography.copy(
    displayLarge = Typography.displayLarge.copy(fontFeatureSettings = "tnum"),
    displayMedium = Typography.displayMedium.copy(fontFeatureSettings = "tnum"),
    displaySmall = Typography.displaySmall.copy(fontFeatureSettings = "tnum"),
    headlineLarge = Typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
    headlineMedium = Typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
    headlineSmall = Typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
    titleLarge = Typography.titleLarge.copy(fontFeatureSettings = "tnum"),
    titleMedium = Typography.titleMedium.copy(fontFeatureSettings = "tnum"),
    titleSmall = Typography.titleSmall.copy(fontFeatureSettings = "tnum"),
    bodyLarge = Typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
    bodyMedium = Typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
    bodySmall = Typography.bodySmall.copy(fontFeatureSettings = "tnum"),
    labelLarge = Typography.labelLarge.copy(fontFeatureSettings = "tnum"),
    labelMedium = Typography.labelMedium.copy(fontFeatureSettings = "tnum"),
    labelSmall = Typography.labelSmall.copy(fontFeatureSettings = "tnum"),
)

private val DarkGreenColorScheme = darkColorScheme(
    primary = Color(0xFF81C784),           // 明るい緑
    onPrimary = Color(0xFF063310),
    primaryContainer = Color(0xFF1B5E20),
    onPrimaryContainer = Color(0xFFC8E6C9),
    secondary = Color(0xFFFFD54F),         // 明るいゴールド
    onSecondary = Color(0xFF3E2D00),
    secondaryContainer = Color(0xFF5C4300),
    onSecondaryContainer = Color(0xFFFFECB3),
    tertiary = Color(0xFF80CBC4),          // 明るいティール
    onTertiary = Color(0xFF003731),
    tertiaryContainer = Color(0xFF004F47),
    onTertiaryContainer = Color(0xFFB2DFDB),
    background = Color(0xFF141815),
    onBackground = Color(0xFFE3E7E3),
    surface = Color(0xFF141815),
    onSurface = Color(0xFFE3E7E3),
    surfaceContainerLowest = Color(0xFF1A1F1B),
    surfaceContainerLow = Color(0xFF1C211D),
    surfaceContainer = Color(0xFF202621),
    surfaceContainerHigh = Color(0xFF272E28),
    surfaceVariant = Color(0xFF252B26),
    onSurfaceVariant = Color(0xFFC0C9C1),
    outline = Color(0xFF8A948B),
    outlineVariant = Color(0xFF3E4740)
)

private val LightGreenColorScheme = lightColorScheme(
    primary = Color(0xFF1B5E20),           // 深い緑 (BaseballGreen)
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC8E6C9),
    onPrimaryContainer = Color(0xFF0A2E0D),
    secondary = Color(0xFFC68400),         // 視認性を確保したゴールド
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFF3C4),
    onSecondaryContainer = Color(0xFF3D2800),
    tertiary = Color(0xFF00695C),          // 深いティール
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFB2DFDB),
    onTertiaryContainer = Color(0xFF00201C),
    background = Color(0xFFFAFAFA),
    onBackground = Color(0xFF181D18),
    surface = Color(0xFFFAFAFA),
    onSurface = Color(0xFF181D18),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF3F6F3),
    surfaceContainerHigh = Color(0xFFECEFEC),
    surfaceVariant = Color(0xFFE8EFE9),
    onSurfaceVariant = Color(0xFF424D43),
    outline = Color(0xFF727D73),
    outlineVariant = Color(0xFFC2CCC3)
)

fun themeColorSwatch(themeColor: AppThemeColor): Color = when (themeColor) {
    AppThemeColor.GREEN -> Color(0xFF1B5E20)
    AppThemeColor.NAVY -> Color(0xFF1A3A6B)
    AppThemeColor.CRIMSON -> Color(0xFF9E1F2E)
    AppThemeColor.ROYAL_BLUE -> Color(0xFF1565C0)
    AppThemeColor.AMBER -> Color(0xFFB45309)
    AppThemeColor.SLATE -> Color(0xFF37474F)
}

private fun resolveColorScheme(darkTheme: Boolean, themeColor: AppThemeColor): ColorScheme {
    if (themeColor == AppThemeColor.GREEN) {
        return if (darkTheme) DarkGreenColorScheme else LightGreenColorScheme
    }
    return if (darkTheme) {
        when (themeColor) {
            AppThemeColor.NAVY -> DarkGreenColorScheme.copy(
                primary = Color(0xFF90B8F8),
                onPrimary = Color(0xFF0A2246),
                primaryContainer = Color(0xFF1A3A6B),
                onPrimaryContainer = Color(0xFFD6E4FF)
            )
            AppThemeColor.CRIMSON -> DarkGreenColorScheme.copy(
                primary = Color(0xFFF28B95),
                onPrimary = Color(0xFF4E0C15),
                primaryContainer = Color(0xFF7A1624),
                onPrimaryContainer = Color(0xFFFFDADE)
            )
            AppThemeColor.ROYAL_BLUE -> DarkGreenColorScheme.copy(
                primary = Color(0xFF82B1FF),
                onPrimary = Color(0xFF082756),
                primaryContainer = Color(0xFF1565C0),
                onPrimaryContainer = Color(0xFFD6E6FF)
            )
            AppThemeColor.AMBER -> DarkGreenColorScheme.copy(
                primary = Color(0xFFFFB74D),
                onPrimary = Color(0xFF462200),
                primaryContainer = Color(0xFF7C3A06),
                onPrimaryContainer = Color(0xFFFFE0B2)
            )
            AppThemeColor.SLATE -> DarkGreenColorScheme.copy(
                primary = Color(0xFFB0BEC5),
                onPrimary = Color(0xFF1C272C),
                primaryContainer = Color(0xFF37474F),
                onPrimaryContainer = Color(0xFFCFD8DC)
            )
            AppThemeColor.GREEN -> DarkGreenColorScheme
        }
    } else {
        when (themeColor) {
            AppThemeColor.NAVY -> LightGreenColorScheme.copy(
                primary = Color(0xFF1A3A6B),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFFD6E4FF),
                onPrimaryContainer = Color(0xFF0B2042)
            )
            AppThemeColor.CRIMSON -> LightGreenColorScheme.copy(
                primary = Color(0xFF9E1F2E),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFFFFDADE),
                onPrimaryContainer = Color(0xFF420610)
            )
            AppThemeColor.ROYAL_BLUE -> LightGreenColorScheme.copy(
                primary = Color(0xFF1565C0),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFFD6E6FF),
                onPrimaryContainer = Color(0xFF07254E)
            )
            AppThemeColor.AMBER -> LightGreenColorScheme.copy(
                primary = Color(0xFFB45309),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFFFFE3C4),
                onPrimaryContainer = Color(0xFF3F1A00)
            )
            AppThemeColor.SLATE -> LightGreenColorScheme.copy(
                primary = Color(0xFF37474F),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFFCFD8DC),
                onPrimaryContainer = Color(0xFF162025)
            )
            AppThemeColor.GREEN -> LightGreenColorScheme
        }
    }
}

@Composable
fun BaseballScoreSheetTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    themeColor: AppThemeColor = AppThemeColor.GREEN,
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = false,
    useRefinedUi: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme =
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val context = LocalContext.current
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            else -> resolveColorScheme(darkTheme = darkTheme, themeColor = themeColor)
        }

    CompositionLocalProvider(
        LocalIsDarkTheme provides darkTheme,
        LocalRefinedUi provides useRefinedUi
    ) {
        if (useRefinedUi) {
            MaterialTheme(
                colorScheme = colorScheme,
                typography = RefinedTypography,
                shapes = RefinedShapes,
                content = content
            )
        } else {
            MaterialTheme(
                colorScheme = colorScheme,
                typography = Typography,
                content = content
            )
        }
    }
}
