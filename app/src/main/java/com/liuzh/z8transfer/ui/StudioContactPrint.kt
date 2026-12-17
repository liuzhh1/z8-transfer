package com.liuzh.z8transfer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics

/**
 * Contact-print motif drawn from our own camera workflow: a focus frame, exposure ticks,
 * two surface layers, a status mark, and the filled action. No foreign fonts or design assets.
 * At its smallest this is a visual sample; it is not a second selectable control.
 */
@Composable
internal fun StudioContactPrint(palette: StudioPalette, modifier: Modifier = Modifier) {
    val c = palette.colors
    Box(modifier.clip(MaterialTheme.shapes.small).background(c.background).clearAndSetSemantics {}) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val u = minOf(w, h)
            fun block(color: Color, x: Float, y: Float, width: Float, height: Float, radius: Float = .04f) =
                drawRoundRect(color, Offset(w * x, h * y), Size(w * width, h * height), CornerRadius(u * radius))
            block(c.surface, .075f, .11f, .85f, .76f, .095f)
            block(palette.camera.panel, .13f, .26f, .43f, .44f, .04f)
            val left = w * .27f
            val top = h * .37f
            val right = w * .43f
            val bottom = h * .59f
            val m = u * .065f
            val br = Path().apply {
                moveTo(left, top + m); lineTo(left, top); lineTo(left + m, top)
                moveTo(right - m, top); lineTo(right, top); lineTo(right, top + m)
                moveTo(right, bottom - m); lineTo(right, bottom); lineTo(right - m, bottom)
                moveTo(left + m, bottom); lineTo(left, bottom); lineTo(left, bottom - m)
            }
            drawPath(br, palette.camera.accent, style = Stroke((u * .025f).coerceAtLeast(1f)))
            block(c.onSurface, .61f, .28f, .20f, .048f)
            block(c.onSurfaceVariant, .61f, .41f, .26f, .040f)
            block(c.surfaceContainerHighest, .61f, .54f, .26f, .16f)
            drawCircle(palette.onSuccess, h * .031f, Offset(w * .67f, h * .62f))
            block(c.primary, .61f, .74f, .27f, .078f)
            block(c.onPrimary, .67f, .766f, .14f, .025f)
            for (i in 0..5) {
                val x = w * (.14f + i * .07f)
                drawLine(c.outline, Offset(x, h * .76f), Offset(x, h * if (i % 3 == 0) .82f else .80f),
                    strokeWidth = (u * .011f).coerceAtLeast(1f))
            }
        }
    }
}
