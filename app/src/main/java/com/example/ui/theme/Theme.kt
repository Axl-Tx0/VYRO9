package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp
import com.example.model.VyroThemeType

val VyroShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun VYRO9Theme(
    themeType: VyroThemeType = VyroThemeType.NEBULA,
    content: @Composable () -> Unit
) {
    val palette = paletteForTheme(themeType)
    val colorScheme = darkColorScheme(
        primary = palette.primary,
        onPrimary = palette.onPrimary,
        primaryContainer = palette.primaryDeep,
        onPrimaryContainer = palette.textPrimary,
        secondary = palette.primaryBright,
        onSecondary = palette.onPrimary,
        secondaryContainer = palette.surfaceCard,
        onSecondaryContainer = palette.textPrimary,
        tertiary = palette.trackAudio,
        background = palette.background,
        onBackground = palette.textPrimary,
        surface = palette.surface,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.surfaceElevated,
        onSurfaceVariant = palette.textSecondary,
        outline = palette.border,
        error = palette.error,
        onError = palette.onPrimary
    )

    CompositionLocalProvider(LocalVyroPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = VyroTypography,
            shapes = VyroShapes,
            content = content
        )
    }
}
