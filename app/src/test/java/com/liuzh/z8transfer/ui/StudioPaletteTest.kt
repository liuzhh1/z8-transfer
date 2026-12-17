package com.liuzh.z8transfer.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/** Numeric checks use actual Compose role colors, not thumbnail pixels or design mock values. */
class StudioPaletteTest {
    @Test fun semanticContrastCoversAllStylesModesAndHighContrast() {
        val rows = mutableListOf("style,appearance,highContrast,role,contrast,floor")
        val failures = mutableListOf<String>()
        for (style in StudioStyle.entries) for (dark in listOf(false, true)) for (highContrast in listOf(false, true)) {
            val palette = studioPalette(style, dark, highContrast)
            val c = palette.colors
            val cam = palette.camera
            fun check(role: String, fore: Color, back: Color, floor: Float = 4.5f) {
                val contrast = contrastRatio(fore, back)
                val row = "$style,${if (dark) "dark" else "light"},$highContrast,$role,${String.format(Locale.ROOT, "%.3f", contrast)},$floor"
                rows += row
                if (contrast < floor) failures += row
            }
            check("background.body", c.onBackground, c.background)
            check("surface.body", c.onSurface, c.surface)
            check("surface.metadata", c.onSurfaceVariant, c.surface)
            check("well.metadata", c.onSurfaceVariant, c.surfaceContainerLow)
            check("drawer.body", c.onSurface, c.surfaceContainer)
            check("dock.body", c.onSurface, c.surfaceContainerHigh)
            check("input.body", c.onSurface, c.surfaceContainerHighest)
            check("action.filled", c.onPrimary, c.primary)
            check("action.inline", c.primary, c.surface)
            check("navigation.active", c.primary, c.surfaceContainerLow)
            check("selection", c.onPrimaryContainer, c.primaryContainer)
            check("selection.ring", c.primary, c.primaryContainer, 3f)
            check("edge.ring", c.outline, c.surface, 3f)
            check("edge.card", c.outline, c.surfaceContainerLow, 3f)
            check("error.text", c.error, c.surface)
            check("error.panel", c.onErrorContainer, c.errorContainer)
            check("success.panel", palette.onSuccess, palette.success)
            check("warning.panel", palette.onWarning, palette.warning)
            check("camera.panel", cam.onPanel, cam.panel)
            check("camera.caption", cam.muted, cam.panel)
            check("camera.status", cam.muted, cam.elevated)
            check("camera.action", cam.accent, cam.panel)
            check("camera.filled", cam.onAccent, cam.accent)
            check("camera.error", cam.error, cam.panel)
            check("camera.boundary", cam.border, cam.panel, 3f)
        }
        System.getProperty("z8.screenshotDir")?.let { dir ->
            File(dir, "contrast-matrix.csv").apply {
                parentFile?.mkdirs()
                writeText(rows.joinToString("\n") + "\n")
            }
        }
        assertEquals(301, rows.size)
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun stylesHaveDistinctLayersAndConsistentSignals() {
        for (dark in listOf(false, true)) {
            val palettes = StudioStyle.entries.map { studioPalette(it, dark) }
            assertEquals(3, palettes.map { it.colors.background }.toSet().size)
            assertEquals(3, palettes.map { it.colors.primary }.toSet().size)
            assertEquals(3, palettes.map { it.colors.surfaceContainerHigh }.toSet().size)
            assertEquals(3, palettes.map { it.camera.panel }.toSet().size)
            assertEquals(1, palettes.map { it.success }.toSet().size)
            assertEquals(1, palettes.map { it.colors.error }.toSet().size)
            assertEquals(1, palettes.map { it.camera.background }.toSet().size)
        }
    }

    private fun contrastRatio(a: Color, b: Color): Float {
        val x = a.luminance() + .05f
        val y = b.luminance() + .05f
        return maxOf(x, y) / minOf(x, y)
    }
}
