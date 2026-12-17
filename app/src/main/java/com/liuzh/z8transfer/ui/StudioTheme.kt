package com.liuzh.z8transfer.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
internal data class StudioCameraPalette(
    val background: Color, val panel: Color, val elevated: Color, val border: Color,
    val onPanel: Color, val muted: Color, val accent: Color, val onAccent: Color, val error: Color,
)

@Immutable
internal data class StudioPalette(
    val colors: ColorScheme,
    val success: Color, val onSuccess: Color,
    val warning: Color, val onWarning: Color,
    val camera: StudioCameraPalette,
    val style: StudioStyle,
    val dark: Boolean,
    val highContrast: Boolean,
)

private fun rgb(hex: Long) = Color(0xFF000000L or hex)

/*
 * One complete color set per style and brightness. The three themes evoke print mat + brass,
 * blued steel, and field canvas respectively. Signal colors do not borrow the theme accent.
 */
private data class Finish(
    val canvas: Long, val paper: Long, val low: Long, val layer: Long, val high: Long, val highest: Long,
    val ink: Long, val quiet: Long, val edge: Long, val rule: Long,
    val action: Long, val onAction: Long, val wash: Long, val onWash: Long,
    val instrument: Long, val instrumentRaised: Long, val instrumentAccent: Long,
)

private val amberDay = Finish(0xF1ECE1, 0xFFFCF4, 0xF8F1E4, 0xEEE3D0, 0xE8D9C0, 0xE0CFB2,
    0x211A13, 0x564837, 0x7A6752, 0xCFBEA4, 0x774507, 0xFFFFFF, 0xF8E2B5, 0x4E2D06, 0x221D17, 0x393024, 0xFFD68B)
private val amberNight = Finish(0x191611, 0x251F17, 0x2A2319, 0x332A1D, 0x3C3021, 0x4A3B28,
    0xFFF3E1, 0xD6C6AB, 0xAA9677, 0x65543B, 0xFFD68B, 0x311D04, 0x5D401D, 0xFFEBBC, 0x221D17, 0x393024, 0xFFD68B)
private val blueDay = Finish(0xE6EFF7, 0xF9FCFF, 0xEDF5FC, 0xDDEAF6, 0xD2E3F3, 0xC6DAEC,
    0x12253A, 0x41576D, 0x607A96, 0xAFC6DC, 0x064E92, 0xFFFFFF, 0xCEE5FF, 0x11385E, 0x172430, 0x283A4C, 0x9DCFFF)
private val blueNight = Finish(0x101923, 0x172430, 0x1C2B39, 0x203347, 0x263D52, 0x2D455B,
    0xEAF4FF, 0xC1D3E5, 0x8AA7C2, 0x4A657D, 0x9DCFFF, 0x132D43, 0x22496B, 0xE2F0FF, 0x172430, 0x283A4C, 0x9DCFFF)
private val forestDay = Finish(0xE8F0E5, 0xF8FCF5, 0xEEF5EA, 0xE1EDDD, 0xD5E5D1, 0xCBDEC7,
    0x182A20, 0x405749, 0x627B68, 0xB0C5B2, 0x1A5A3E, 0xFFFFFF, 0xCCEAD6, 0x194731, 0x1B2821, 0x2B4033, 0xA9E3BF)
private val forestNight = Finish(0x121D15, 0x1A2820, 0x203127, 0x273B2F, 0x2E4537, 0x365241,
    0xECF7ED, 0xC6D9CB, 0x90AC98, 0x4D6956, 0xA9E3BF, 0x153321, 0x2D5540, 0xE7F9ED, 0x1B2821, 0x2B4033, 0xA9E3BF)

internal fun studioPalette(style: StudioStyle, dark: Boolean, highContrast: Boolean = false): StudioPalette {
    val f = when (style) {
        StudioStyle.AMBER -> if (dark) amberNight else amberDay
        StudioStyle.BLUE -> if (dark) blueNight else blueDay
        StudioStyle.FOREST -> if (dark) forestNight else forestDay
    }
    val opposite = when (style) {
        StudioStyle.AMBER -> if (dark) amberDay else amberNight
        StudioStyle.BLUE -> if (dark) blueDay else blueNight
        StudioStyle.FOREST -> if (dark) forestDay else forestNight
    }
    val seed = if (dark) darkColorScheme() else lightColorScheme()
    val signal = rgb(if (dark) 0x12382F else 0xD7F3E9)
    val onSignal = rgb(if (dark) 0xBDFAEB else 0x084538)
    val onSurface = rgb(f.ink)
    val strongEdge = rgb(if (highContrast) f.ink else f.edge)
    val action = rgb(f.action)
    val onAction = rgb(f.onAction)
    val colors = seed.copy(
        primary = action, onPrimary = onAction,
        primaryContainer = rgb(f.wash), onPrimaryContainer = rgb(f.onWash),
        inversePrimary = rgb(opposite.action),
        secondary = rgb(f.quiet), onSecondary = rgb(if (dark) f.canvas else 0xFFFFFF),
        secondaryContainer = rgb(f.layer), onSecondaryContainer = onSurface,
        tertiary = onSignal, onTertiary = signal,
        tertiaryContainer = signal, onTertiaryContainer = onSignal,
        background = rgb(f.canvas), onBackground = onSurface,
        surface = rgb(f.paper), onSurface = onSurface,
        surfaceVariant = rgb(f.high), onSurfaceVariant = rgb(if (highContrast) f.ink else f.quiet),
        inverseSurface = rgb(opposite.paper), inverseOnSurface = rgb(opposite.ink),
        outline = strongEdge, outlineVariant = if (highContrast) strongEdge else rgb(f.rule),
        surfaceTint = action,
        surfaceBright = rgb(if (dark) f.highest else f.paper),
        surfaceDim = rgb(if (dark) f.canvas else f.highest),
        surfaceContainerLowest = rgb(if (dark) f.canvas else 0xFFFFFF),
        surfaceContainerLow = rgb(f.low), surfaceContainer = rgb(f.layer),
        surfaceContainerHigh = rgb(f.high), surfaceContainerHighest = rgb(f.highest),
        error = rgb(if (dark) 0xFFB8AC else 0x9E2730),
        onError = rgb(if (dark) 0x4A1016 else 0xFFFFFF),
        errorContainer = rgb(if (dark) 0x482128 else 0xFFE7E3),
        onErrorContainer = rgb(if (dark) 0xFFDAD4 else 0x771B25),
        scrim = Color.Black,
    )
    return StudioPalette(
        colors, signal, onSignal, rgb(if (dark) 0x46301D else 0xFBEBD1), rgb(if (dark) 0xFFE6B6 else 0x633D12),
        StudioCameraPalette(rgb(0x111317), rgb(f.instrument), rgb(f.instrumentRaised),
            rgb(if (highContrast) 0xDBDDE1 else 0x8B9099), rgb(0xF2F3F4),
            rgb(if (highContrast) 0xF2F3F4 else 0xCFD2D8), rgb(f.instrumentAccent),
            rgb(0x181A1D), rgb(0xFFB8AC)),
        style, dark, highContrast,
    )
}

internal fun studioColors(style: StudioStyle, dark: Boolean): ColorScheme = studioPalette(style, dark).colors
internal val LocalStudioPalette = staticCompositionLocalOf { studioPalette(StudioStyle.AMBER, false) }

private val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp), small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp), large = RoundedCornerShape(18.dp), extraLarge = RoundedCornerShape(26.dp),
)
private fun text(size: Int, height: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = FontFamily.Default, fontSize = size.sp, lineHeight = height.sp, fontWeight = weight)
private val StudioType = Typography(
    headlineSmall = text(25, 32, FontWeight.SemiBold),
    titleLarge = text(21, 28, FontWeight.SemiBold),
    titleMedium = text(17, 24, FontWeight.SemiBold),
    titleSmall = text(15, 21, FontWeight.SemiBold),
    bodyLarge = text(16, 24),
    bodyMedium = text(14, 21),
    bodySmall = text(13, 19),
    labelLarge = text(14, 20, FontWeight.Medium),
    labelMedium = text(12, 16, FontWeight.Medium),
    labelSmall = text(11, 15, FontWeight.Medium),
)

@Composable
internal fun Z8Theme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    style: StudioStyle = StudioStyle.AMBER,
    highContrast: Boolean = false,
    content: @Composable () -> Unit,
) {
    val palette = remember(style, darkTheme, highContrast) { studioPalette(style, darkTheme, highContrast) }
    MaterialTheme(colorScheme = palette.colors, typography = StudioType, shapes = StudioShapes) {
        CompositionLocalProvider(LocalStudioPalette provides palette, LocalContentColor provides palette.colors.onBackground, content = content)
    }
}
