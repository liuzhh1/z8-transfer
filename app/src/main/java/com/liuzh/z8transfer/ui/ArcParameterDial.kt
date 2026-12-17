package com.liuzh.z8transfer.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liuzh.z8transfer.core.ParameterScale
import com.liuzh.z8transfer.core.ShootingParameter
import kotlin.math.*

internal const val ARC_STOP_RADIANS = .22f

internal fun arcDragPosition(position: Float, deltaRadians: Float, count: Int): Float =
    if (count <= 1) 0f else (position + deltaRadians / ARC_STOP_RADIANS).coerceIn(0f, (count - 1).toFloat())

/** Values and labels come from the camera; this control never sends camera commands. */
@Composable
internal fun ArcParameterDial(parameter: ShootingParameter, scale: ParameterScale, value: Long, enabled: Boolean,
    onValue: (Long) -> Unit, onScrolling: (Boolean) -> Unit, opacity: Float, showReadout: Boolean = true) {
    val camera = LocalStudioPalette.current.camera
    val haptic = LocalHapticFeedback.current
    val update by rememberUpdatedState(onValue)
    val moving by rememberUpdatedState(onScrolling)
    var dragging by remember { mutableStateOf(false) }
    var position by remember(parameter.setting) { mutableFloatStateOf(scale.indexOf(value).toFloat()) }
    val snappedPosition by animateFloatAsState(position,
        animationSpec = if (dragging) tween(0) else spring(dampingRatio = .85f, stiffness = 650f), label = "arc-snap")
    val visiblePosition = if (dragging) position else snappedPosition
    LaunchedEffect(value, enabled, scale, dragging) { if (!dragging) position = scale.indexOf(value).toFloat() }
    DisposableEffect(Unit) { onDispose { moving(false) } }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    } }
    Canvas(Modifier.fillMaxWidth().aspectRatio(1.85f).testTag("parameter-dial")
        .semantics {
            contentDescription = "${parameter.setting.title}半圆拨盘"
            stateDescription = "盘面角度 ${visiblePosition * ARC_STOP_RADIANS * 180f / PI.toFloat()}"
            progressBarRangeInfo = ProgressBarRangeInfo(scale.indexOf(value).toFloat(), 0f..maxOf(0, scale.count - 1).toFloat(), maxOf(0, scale.count - 2))
            if (!enabled) disabled()
            setProgress { target ->
                if (!enabled || scale.count == 0 || !target.isFinite()) false else {
                    val index = target.roundToInt().coerceIn(0, scale.count - 1)
                    position = index.toFloat(); onValue(scale.valueAt(index)); true
                }
            }
        }
        .pointerInput(parameter.setting, scale, enabled) {
            if (!enabled || scale.count == 0) return@pointerInput
            var dragPosition = position
            var lastIndex = position.roundToInt()
            fun finish() {
                position = dragPosition.roundToInt().coerceIn(0, scale.count - 1).toFloat()
                dragging = false; moving(false)
            }
            try {
                detectDragGestures(onDragStart = {
                    dragPosition = position; lastIndex = position.roundToInt(); dragging = true; moving(true)
                }, onDragEnd = { finish() }, onDragCancel = { finish() }) { change, amount ->
                    change.consume()
                    val center = Offset(size.width / 2f, size.width * .54f + 12.dp.toPx())
                    val previous = change.position - amount - center
                    val current = change.position - center
                    if (previous.getDistance() > 24.dp.toPx() && current.getDistance() > 24.dp.toPx()) {
                        var delta = atan2(current.y, current.x) - atan2(previous.y, previous.x)
                        if (delta > PI) delta -= (2 * PI).toFloat()
                        if (delta < -PI) delta += (2 * PI).toFloat()
                        dragPosition = arcDragPosition(dragPosition, delta, scale.count)
                        position = dragPosition
                        val index = dragPosition.roundToInt()
                        if (index != lastIndex) {
                            lastIndex = index; update(scale.valueAt(index))
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                }
            } finally {
                dragging = false
                moving(false)
            }
        }) {
        val radius = size.width * .54f
        val center = Offset(size.width / 2, radius + 12.dp.toPx())
        val bounds = Offset(center.x - radius, center.y - radius)
        val diameter = Size(radius * 2, radius * 2)
        fun point(angle: Double, distance: Float) = Offset(center.x + cos(angle).toFloat() * distance,
            center.y + sin(angle).toFloat() * distance)
        clipRect {
            drawArc(Color.Black.copy(alpha = opacity.coerceIn(0f, 1f)), 180f, 180f, true, bounds, diameter)
            drawArc(Color.White.copy(alpha = .28f), 180f, 180f, false, bounds, diameter, style = Stroke(.8.dp.toPx()))
            val first = floor(visiblePosition - 8).toInt().coerceAtLeast(0)
            val last = ceil(visiblePosition + 8).toInt().coerceAtMost(scale.count - 1)
            for (index in first..last) {
                val angle = -PI / 2 + (visiblePosition - index) * ARC_STOP_RADIANS
                for (minor in 0..3) {
                    if (index == scale.count - 1 && minor != 0) continue
                    val a = angle - minor * ARC_STOP_RADIANS / 4
                    if (a < -PI || a > 0) continue
                    val selected = minor == 0 && index == visiblePosition.roundToInt()
                    val length = if (selected) 25.dp.toPx() else if (minor == 0) 17.dp.toPx() else 8.dp.toPx()
                    drawLine(if (selected) camera.accent else Color.White.copy(alpha = if (minor == 0) .88f else .34f),
                        point(a, radius - length - 5.dp.toPx()), point(a, radius - 5.dp.toPx()),
                        if (selected) 2.dp.toPx() else 1.dp.toPx())
                }
                // Absolute label cadence keeps labels stable as the scale crosses a stop.
                if (index % 2 == 0 && angle in -PI..0.0) {
                    val location = point(angle, radius - 39.dp.toPx())
                    val label = parameter.label(scale.valueAt(index))
                    paint.textSize = 10.sp.toPx()
                    paint.color = android.graphics.Color.WHITE
                    val maxWidth = radius * ARC_STOP_RADIANS * 1.5f
                    if (paint.measureText(label) > maxWidth) paint.textSize *= maxWidth / paint.measureText(label)
                    drawIntoCanvas { canvas ->
                        val native = canvas.nativeCanvas
                        val save = native.save()
                        native.rotate((angle * 180 / PI + 90).toFloat(), location.x, location.y)
                        native.drawText(label, location.x, location.y - (paint.ascent() + paint.descent()) / 2, paint)
                        native.restoreToCount(save)
                    }
                }
            }
            val top = center.y - radius
            val pointer = Path().apply {
                moveTo(center.x - 4.dp.toPx(), top)
                lineTo(center.x + 4.dp.toPx(), top)
                lineTo(center.x, top + 9.dp.toPx()); close()
            }
            drawPath(pointer, camera.accent)
            if (showReadout) {
            val readoutScale = ((size.height - top) / 124.dp.toPx()).coerceIn(0f, 1f)
            paint.color = camera.accent.toArgb()
            paint.textSize = 25.sp.toPx() * readoutScale
            val current = parameter.label(value)
            val maxValueWidth = size.width * .5f
            if (paint.measureText(current) > maxValueWidth) paint.textSize *= maxValueWidth / paint.measureText(current)
            drawIntoCanvas { it.nativeCanvas.drawText(current, center.x, top + 92.dp.toPx() * readoutScale, paint) }
            paint.color = android.graphics.Color.LTGRAY
            paint.textSize = 10.sp.toPx() * readoutScale
            val title = parameter.setting.title
            if (paint.measureText(title) > maxValueWidth) paint.textSize *= maxValueWidth / paint.measureText(title)
            drawIntoCanvas { it.nativeCanvas.drawText(title, center.x, top + 112.dp.toPx() * readoutScale, paint) }
            }
        }
    }
}
