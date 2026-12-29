package com.naimish.opendeepx.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object DeepXColors {
    val Bg = Color(0xFF060A12)
    val Surface = Color(0xFF0D1524)
    val SurfaceAlt = Color(0xFF131E33)
    val Hairline = Color(0xFF1E3252)
    val HairlineBright = Color(0xFF2D5585)
    val Cyan = Color(0xFF38BDF8)
    val CyanDim = Color(0x2238BDF8)
    val Emerald = Color(0xFF34D399)
    val EmeraldDim = Color(0x2234D399)
    val Amber = Color(0xFFF59E0B)
    val AmberDim = Color(0x22F59E0B)
    val Danger = Color(0xFFEF4444)
    val DangerDim = Color(0x22EF4444)
    val Ink = Color(0xFFE6F2FF)
    val InkSoft = Color(0xFF94A3B8)
    val InkDim = Color(0xFF64748B)
}

private val CockpitColorScheme = darkColorScheme(
    primary = DeepXColors.Cyan,
    onPrimary = Color(0xFF03111E),
    secondary = DeepXColors.Emerald,
    background = DeepXColors.Bg,
    onBackground = DeepXColors.Ink,
    surface = DeepXColors.Surface,
    onSurface = DeepXColors.Ink,
    surfaceVariant = DeepXColors.SurfaceAlt,
    onSurfaceVariant = DeepXColors.InkSoft,
    outline = DeepXColors.Hairline,
    error = DeepXColors.Danger
)

@Composable
fun OpenDeepXTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CockpitColorScheme,
        content = content
    )
}
