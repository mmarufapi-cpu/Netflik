package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

val LocalIsDarkTheme = compositionLocalOf { true }

private val NetflikDarkColorScheme = darkColorScheme(
    primary = NetflikRed,
    onPrimary = Color.White,
    primaryContainer = NetflikRedContainerDark,
    onPrimaryContainer = Color.White.copy(alpha = 0.92f),
    secondary = NetflikGold,
    onSecondary = NetflikDarkBackground,
    secondaryContainer = NetflikDarkSurface,
    onSecondaryContainer = NetflikDarkTextPrimary,
    tertiary = ShieldGreenBright,
    onTertiary = Color(0xFF04201E),
    tertiaryContainer = ShieldGreenContainerDark,
    onTertiaryContainer = ShieldGreenBright,
    background = NetflikDarkBackground,
    onBackground = NetflikDarkTextPrimary,
    surface = NetflikDarkBackground,
    onSurface = NetflikDarkTextPrimary,
    surfaceVariant = NetflikDarkSurface,
    onSurfaceVariant = NetflikDarkTextMuted,
    surfaceContainerLowest = NetflikBlack,
    surfaceContainerLow = NetflikDarkSheet,
    surfaceContainer = NetflikDarkSurface,
    surfaceContainerHigh = NetflikDarkSurfaceElevated,
    surfaceContainerHighest = Color(0xFF333333),
    outline = NetflikDarkOutline,
    outlineVariant = NetflikDarkDivider,
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF2B0000),
)

private val NetflikLightColorScheme = lightColorScheme(
    primary = NetflikRed,
    onPrimary = Color.White,
    primaryContainer = NetflikRedContainerLight,
    onPrimaryContainer = NetflikRedDark,
    secondary = NetflikGold,
    onSecondary = Color.White,
    secondaryContainer = NetflikLightSurface,
    onSecondaryContainer = NetflikLightTextPrimary,
    tertiary = ShieldGreen,
    onTertiary = Color.White,
    tertiaryContainer = ShieldGreenContainerLight,
    onTertiaryContainer = Color(0xFF06564C),
    background = NetflikLightBackground,
    onBackground = NetflikLightTextPrimary,
    surface = NetflikLightBackground,
    onSurface = NetflikLightTextPrimary,
    surfaceVariant = NetflikLightSurface,
    onSurfaceVariant = NetflikLightTextMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = NetflikLightSheet,
    surfaceContainer = NetflikLightSurface,
    surfaceContainerHigh = NetflikLightSurfaceElevated,
    surfaceContainerHighest = Color(0xFFDCDADA),
    outline = NetflikLightOutline,
    outlineVariant = NetflikLightDivider,
    error = Color(0xFFC62828),
    onError = Color.White,
)

private val NetflikShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun StreambertTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    val colorScheme = if (darkTheme) NetflikDarkColorScheme else NetflikLightColorScheme

    CompositionLocalProvider(LocalIsDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = StreambertTypography,
            shapes = NetflikShapes,
            content = content,
        )
    }
}
