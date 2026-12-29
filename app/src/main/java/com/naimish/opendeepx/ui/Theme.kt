package com.naimish.opendeepx.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Live reactive visual state driven by the iOS-style Liquid Glass Sliders in Settings.
 */
object DeepXVisualState {
    private val _glassIntensity = MutableStateFlow(0.78f)
    val glassIntensity: StateFlow<Float> = _glassIntensity.asStateFlow()

    private val _orbScale = MutableStateFlow(1.0f)
    val orbScale: StateFlow<Float> = _orbScale.asStateFlow()

    fun load(glass: Float, orb: Float) {
        _glassIntensity.value = glass.coerceIn(0.35f, 1.0f)
        _orbScale.value = orb.coerceIn(0.75f, 1.25f)
    }

    fun setGlassIntensity(v: Float) { _glassIntensity.value = v.coerceIn(0.35f, 1.0f) }
    fun setOrbScale(v: Float) { _orbScale.value = v.coerceIn(0.75f, 1.25f) }
}

/**
 * OpenDeepX v2 — Obsidian Glass Cockpit Design System.
 * Layered tonal surfaces, restrained hairline borders (white @ 8%),
 * and sharp cyan/blue/emerald/amber/coral accents with zero neon wireframe clutter.
 */
object DeepXColors {
    // Background vertical obsidian gradient stops
    val BgTop = Color(0xFF050811)
    val BgMid = Color(0xFF080E1C)
    val BgBottom = Color(0xFF05070F)
    val Bg = BgTop

    // Layered tonal surfaces
    val SurfaceLow = Color(0xE00C1424)      // #0C1424 @ 88% (top bar / nav)
    val SurfaceCard = Color(0xEB111B2E)     // #111B2E @ 92% (cards / bubbles / sheets)
    val SurfaceElevated = Color(0xFF16233B) // #16233B (dock / active pills / dialogs)
    val Surface = SurfaceCard
    val SurfaceAlt = SurfaceElevated

    // Subtle hairlines — active glow ONLY on focused/active element
    val Hairline = Color.White.copy(alpha = 0.08f)
    val HairlineSoft = Color.White.copy(alpha = 0.05f)
    val HairlineActive = Color(0xFF22D3EE).copy(alpha = 0.40f)
    val HairlineBright = HairlineActive

    // Refined semantic accents
    val PrimaryCyan = Color(0xFF22D3EE)
    val ElectricBlue = Color(0xFF3B82F6)
    val EmeraldLive = Color(0xFF10B981)
    val AmberShield = Color(0xFFF59E0B)
    val CoralStop = Color(0xFFFB7185)

    // Backwards-compatible aliases
    val Cyan = PrimaryCyan
    val CyanDim = PrimaryCyan.copy(alpha = 0.14f)
    val Emerald = EmeraldLive
    val EmeraldDim = EmeraldLive.copy(alpha = 0.14f)
    val Amber = AmberShield
    val AmberDim = AmberShield.copy(alpha = 0.15f)
    val Danger = CoralStop
    val DangerDim = CoralStop.copy(alpha = 0.15f)

    // High-contrast ink hierarchy
    val Ink = Color(0xFFF1F5F9)
    val InkSoft = Color(0xFF94A3B8)
    val InkDim = Color(0xFF64748B)

    // Provider brand status dots
    val DotOpenAi = Color(0xFF10B981)
    val DotAnthropic = Color(0xFFF59E0B)
    val DotGemini = Color(0xFF38BDF8)
    val DotXai = Color(0xFFE2E8F0)
    val DotCustom = Color(0xFFA78BFA)

    val BackgroundBrush = Brush.verticalGradient(
        colors = listOf(BgTop, BgMid, BgBottom)
    )
    val PrimaryGradient = Brush.linearGradient(
        colors = listOf(PrimaryCyan, ElectricBlue)
    )
    val UserBubbleBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF143154),
            Color(0xFF102442)
        )
    )
}

private val CockpitTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 23.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.4).sp,
        color = DeepXColors.Ink
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.1).sp,
        color = DeepXColors.Ink
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = DeepXColors.Ink
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        color = DeepXColors.Ink
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        color = DeepXColors.InkSoft
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp,
        color = DeepXColors.Ink
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp,
        color = DeepXColors.InkSoft
    )
)

private val CockpitColorScheme = darkColorScheme(
    primary = DeepXColors.PrimaryCyan,
    onPrimary = Color(0xFF04101C),
    secondary = DeepXColors.ElectricBlue,
    onSecondary = Color.White,
    tertiary = DeepXColors.EmeraldLive,
    background = DeepXColors.BgTop,
    onBackground = DeepXColors.Ink,
    surface = DeepXColors.SurfaceCard,
    onSurface = DeepXColors.Ink,
    surfaceVariant = DeepXColors.SurfaceElevated,
    onSurfaceVariant = DeepXColors.InkSoft,
    outline = DeepXColors.Hairline,
    error = DeepXColors.CoralStop
)

@Composable
fun OpenDeepXTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CockpitColorScheme,
        typography = CockpitTypography,
        content = content
    )
}
