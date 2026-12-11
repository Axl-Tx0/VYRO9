package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.model.VyroThemeType

@Immutable
data class VyroPalette(
    val themeType: VyroThemeType,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceCard: Color,
    val border: Color,
    val primary: Color,
    val primaryBright: Color,
    val primaryDeep: Color,
    val onPrimary: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val trackVideo: Color,
    val trackAudio: Color,
    val trackText: Color,
    val trackEffect: Color,
    val trackOverlay: Color,
    val success: Color,
    val warning: Color,
    val error: Color
)

val NebulaPalette = VyroPalette(
    themeType = VyroThemeType.NEBULA,
    background = Color(0xFF07070B),
    surface = Color(0xFF101017),
    surfaceElevated = Color(0xFF171722),
    surfaceCard = Color(0xFF1C1B29),
    border = Color(0xFF2B2840),
    primary = Color(0xFF8B5CF6),
    primaryBright = Color(0xFFA855F7),
    primaryDeep = Color(0xFF6D28D9),
    onPrimary = Color(0xFFFFFFFF),
    textPrimary = Color(0xFFF5F3FF),
    textSecondary = Color(0xFFB7B3CE),
    textMuted = Color(0xFF7B7696),
    trackVideo = Color(0xFF3B2866),
    trackAudio = Color(0xFF123B4B),
    trackText = Color(0xFF5B2D90),
    trackEffect = Color(0xFF6B21A8),
    trackOverlay = Color(0xFF312E81),
    success = Color(0xFF22C55E),
    warning = Color(0xFFF59E0B),
    error = Color(0xFFEF4444)
)

val PulsePalette = VyroPalette(
    themeType = VyroThemeType.PULSE,
    background = Color(0xFF06080F),
    surface = Color(0xFF0D121E),
    surfaceElevated = Color(0xFF141C2E),
    surfaceCard = Color(0xFF182238),
    border = Color(0xFF1E3254),
    primary = Color(0xFF2563EB),
    primaryBright = Color(0xFF00D4FF),
    primaryDeep = Color(0xFF1D4ED8),
    onPrimary = Color(0xFFFFFFFF),
    textPrimary = Color(0xFFF0F8FF),
    textSecondary = Color(0xFFA5BFE0),
    textMuted = Color(0xFF6A85A8),
    trackVideo = Color(0xFF1E3A5F),
    trackAudio = Color(0xFF0F4C5C),
    trackText = Color(0xFF1D4ED8),
    trackEffect = Color(0xFF0369A1),
    trackOverlay = Color(0xFF1E40AF),
    success = Color(0xFF10B981),
    warning = Color(0xFFF59E0B),
    error = Color(0xFFEF4444)
)

val InfernoPalette = VyroPalette(
    themeType = VyroThemeType.INFERNO,
    background = Color(0xFF0A0607),
    surface = Color(0xFF140B0D),
    surfaceElevated = Color(0xFF1F1114),
    surfaceCard = Color(0xFF271418),
    border = Color(0xFF471D24),
    primary = Color(0xFFDC2626),
    primaryBright = Color(0xFFFF3B5C),
    primaryDeep = Color(0xFF991B1B),
    onPrimary = Color(0xFFFFFFFF),
    textPrimary = Color(0xFFFFF1F2),
    textSecondary = Color(0xFFD6A8AE),
    textMuted = Color(0xFF94666D),
    trackVideo = Color(0xFF5C1D24),
    trackAudio = Color(0xFF4A2511),
    trackText = Color(0xFF991B1B),
    trackEffect = Color(0xFFBE123C),
    trackOverlay = Color(0xFF7F1D1D),
    success = Color(0xFF22C55E),
    warning = Color(0xFFF59E0B),
    error = Color(0xFFFF4D6D)
)

val ChromePalette = VyroPalette(
    themeType = VyroThemeType.CHROME,
    background = Color(0xFF08080A),
    surface = Color(0xFF121215),
    surfaceElevated = Color(0xFF1B1B20),
    surfaceCard = Color(0xFF232329),
    border = Color(0xFF383842),
    primary = Color(0xFFE4E4E7),
    primaryBright = Color(0xFFFFFFFF),
    primaryDeep = Color(0xFF71717A),
    onPrimary = Color(0xFF09090B),
    textPrimary = Color(0xFFFAFAFA),
    textSecondary = Color(0xFFA1A1AA),
    textMuted = Color(0xFF71717A),
    trackVideo = Color(0xFF2E2E36),
    trackAudio = Color(0xFF253237),
    trackText = Color(0xFF3F3F46),
    trackEffect = Color(0xFF52525B),
    trackOverlay = Color(0xFF27272A),
    success = Color(0xFF4ADE80),
    warning = Color(0xFFFBBF24),
    error = Color(0xFFF87171)
)

fun paletteForTheme(themeType: VyroThemeType): VyroPalette = when (themeType) {
    VyroThemeType.NEBULA -> NebulaPalette
    VyroThemeType.PULSE -> PulsePalette
    VyroThemeType.INFERNO -> InfernoPalette
    VyroThemeType.CHROME -> ChromePalette
}

val LocalVyroPalette = staticCompositionLocalOf { NebulaPalette }
