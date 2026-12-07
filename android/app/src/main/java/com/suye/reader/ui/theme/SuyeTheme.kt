package com.suye.reader.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.suye.reader.model.ThemeMode

data class PaperColors(
    val background: Color,
    val surface: Color,
    val elevated: Color,
    val ink: Color,
    val muted: Color,
    val border: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentInk: Color
)

val DayPaperColors = PaperColors(
    background = Color(0xFFFBF9F5),
    surface = Color(0xFFF3EFE6),
    elevated = Color(0xFFFFFFFF),
    ink = Color(0xFF1C1917),
    muted = Color(0xFF57534E),
    border = Color(0xFFE5DFD3),
    accent = Color(0xFF9A3412),
    accentSoft = Color(0xFFF7ECE6),
    accentInk = Color(0xFFFFFFFF)
)

val SepiaPaperColors = PaperColors(
    background = Color(0xFFF4ECD8),
    surface = Color(0xFFEAE0C8),
    elevated = Color(0xFFF8F2E4),
    ink = Color(0xFF3D2F20),
    muted = Color(0xFF68553F),
    border = Color(0xFFDDD0B4),
    accent = Color(0xFF854D0E),
    accentSoft = Color(0xFFE9DEC2),
    accentInk = Color(0xFFFFFDF7)
)

val NightPaperColors = PaperColors(
    background = Color(0xFF161513),
    surface = Color(0xFF211F1C),
    elevated = Color(0xFF282521),
    ink = Color(0xFFE6E1D6),
    muted = Color(0xFFA8A297),
    border = Color(0xFF332F29),
    accent = Color(0xFFD97706),
    accentSoft = Color(0xFF332718),
    accentInk = Color(0xFF161513)
)

val LocalPaperColors = staticCompositionLocalOf { DayPaperColors }

@Composable
fun SuyeReaderTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val paper = when (themeMode) {
        ThemeMode.DAY -> DayPaperColors
        ThemeMode.SEPIA -> SepiaPaperColors
        ThemeMode.NIGHT -> NightPaperColors
    }

    val colorScheme = if (themeMode == ThemeMode.NIGHT) {
        darkColorScheme(
            primary = paper.accent,
            onPrimary = paper.accentInk,
            background = paper.background,
            onBackground = paper.ink,
            surface = paper.surface,
            onSurface = paper.ink,
            outline = paper.border
        )
    } else {
        lightColorScheme(
            primary = paper.accent,
            onPrimary = paper.accentInk,
            background = paper.background,
            onBackground = paper.ink,
            surface = paper.surface,
            onSurface = paper.ink,
            outline = paper.border
        )
    }

    CompositionLocalProvider(LocalPaperColors provides paper) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
