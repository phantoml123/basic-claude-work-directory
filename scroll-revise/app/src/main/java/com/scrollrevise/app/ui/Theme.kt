package com.scrollrevise.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object Palette {
    val Accent = Color(0xFF7CF3B5)
    val OnAccent = Color(0xFF00210F)
    val Wrong = Color(0xFFFF7A7A)
    val Partial = Color(0xFFFFD166)
    val Info = Color(0xFF8AB4FF)
    val Background = Color(0xFF0E0F13)
    val Surface = Color(0xFF181A20)
    val SurfaceHigh = Color(0xFF22252D)
    val Text = Color(0xFFF2F3F5)
    val TextMuted = Color(0xFFA2A7B3)
    val Outline = Color(0xFF3A3E48)
}

private val colors = darkColorScheme(
    primary = Palette.Accent,
    onPrimary = Palette.OnAccent,
    secondary = Palette.Info,
    background = Palette.Background,
    onBackground = Palette.Text,
    surface = Palette.Surface,
    onSurface = Palette.Text,
    surfaceVariant = Palette.SurfaceHigh,
    onSurfaceVariant = Palette.TextMuted,
    surfaceContainer = Palette.Surface,
    surfaceContainerHigh = Palette.SurfaceHigh,
    surfaceContainerHighest = Palette.SurfaceHigh,
    outline = Palette.Outline,
    outlineVariant = Palette.Outline,
    error = Palette.Wrong,
)

@Composable
fun ScrollReviseTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, content = content)
}
