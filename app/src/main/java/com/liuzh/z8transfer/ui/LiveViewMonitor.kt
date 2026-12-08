package com.liuzh.z8transfer.ui

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.core.graphics.scale
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liuzh.z8transfer.core.MonitorAnalysis
import com.liuzh.z8transfer.core.analyzeMonitor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal data class PreviewAnalysis(val source: Bitmap, val frameNumber: Long, val receivedAt: Long, val width: Int, val height: Int, val values: MonitorAnalysis,
    val overlay: Bitmap?, val mask: Bitmap?)

internal fun PreviewAnalysis.matches(frame: Bitmap, frameNumber: Long, receivedAt: Long): Boolean =
    source === frame && this.frameNumber == frameNumber && this.receivedAt == receivedAt &&
        width == frame.width && height == frame.height

@Composable
internal fun LiveViewMonitor(frame: Bitmap?, histogram: Boolean, zebra: Boolean, peaking: Boolean,
    grid: Boolean, modifier: Modifier = Modifier, rgb: Boolean = false, zebraThreshold: Int = 235,
    edgeThreshold: Int = 38, frameNumber: Long = 0, receivedAt: Long = 0, frameFresh: Boolean = true) {
    val latest by rememberUpdatedState(Triple(frame, frameNumber, receivedAt))
    var result by remember { mutableStateOf<PreviewAnalysis?>(null) }
    var unavailable by remember { mutableStateOf(false) }
    // One bounded analysis job; spatial layers are tied to the exact source frame. The camera and UI never wait for pixel processing.
    LaunchedEffect(histogram, zebra, peaking, zebraThreshold, edgeThreshold) {
        result = null; unavailable = false
        if (!histogram && !zebra && !peaking) return@LaunchedEffect
        var previous: Triple<Bitmap?,Long,Long>? = null
        while (isActive) {
            val snapshot = latest
            val source = snapshot.first
            if (source != null && snapshot != previous) {
                try {
                    result = withContext(Dispatchers.Default) {
                        val factor = min(1f, (if (zebra || peaking) 512f else 256f) / maxOf(source.width, source.height))
                        val width = (source.width * factor).roundToInt().coerceAtLeast(1)
                        val height = (source.height * factor).roundToInt().coerceAtLeast(1)
                        val sample = source.scale(width, height, true)
                        val pixels = IntArray(width * height)
                        try { sample.getPixels(pixels, 0, width, 0, 0, width, height) }
                        finally { if (sample !== source) sample.recycle() }
                        val values = analyzeMonitor(pixels, width, height, zebra, peaking, zebraThreshold, edgeThreshold)
                        PreviewAnalysis(source, snapshot.second, snapshot.third, source.width, source.height, values,
                            if (peaking) Bitmap.createBitmap(values.overlay, width, height, Bitmap.Config.ARGB_8888) else null,
                            if (zebra) Bitmap.createBitmap(values.zebraMask, width, height, Bitmap.Config.ARGB_8888) else null)
                    }
                    unavailable = false
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { result = null; unavailable = true }
                previous = snapshot
            }
            delay(if (zebra || peaking) 33 else 200)
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (frame != null) {
            Image(frame.asImageBitmap(), "相机实时取景", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            val analysis = result?.takeIf { frameFresh && it.matches(frame, frameNumber, receivedAt) }
            // Draw stripes at screen density, then mask by real preview highlights. This keeps stripes
            // fine and consistent when changing orientation or displaying a low-resolution preview.
            analysis?.mask?.let { mask ->
                val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
                val maskPaint = remember { Paint(Paint.FILTER_BITMAP_FLAG).apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                } }
                Canvas(Modifier.fillMaxSize().testTag("monitor-zebra")) {
                    val factor = min(size.width / frame.width, size.height / frame.height)
                    val w = frame.width * factor; val h = frame.height * factor
                    val left = (size.width - w) / 2; val top = (size.height - h) / 2
                    drawIntoCanvas { canvas ->
                        val native = canvas.nativeCanvas
                        val bounds = RectF(left, top, left+w, top+h)
                        val save = native.saveLayer(bounds, null)
                        native.clipRect(bounds)
                        paint.color = 0xB3FFFFFF.toInt(); paint.strokeWidth = 3.dp.toPx()
                        native.drawRect(bounds, paint)
                        paint.color = 0xCC111111.toInt()
                        var x = left - h
                        while (x < left + w) {
                            native.drawLine(x, top+h, x+h, top, paint)
                            x += 8.dp.toPx()
                        }
                        native.drawBitmap(mask, null, bounds, maskPaint)
                        native.restoreToCount(save)
                    }
                }
            }
            analysis?.overlay?.let {
                Image(it.asImageBitmap(), "峰值对焦叠层", Modifier.fillMaxSize().testTag("monitor-overlay"), contentScale = ContentScale.Fit)
            }
            if (grid) Canvas(Modifier.fillMaxSize().testTag("monitor-grid")) {
                val factor = min(size.width / frame.width, size.height / frame.height)
                val w = frame.width * factor; val h = frame.height * factor
                val left = (size.width - w) / 2; val top = (size.height - h) / 2
                for (part in 1..2) {
                    val x = left + w*part/3; val y = top + h*part/3
                    drawLine(Color.Black.copy(alpha = .35f), Offset(x,top), Offset(x,top+h), 2.dp.toPx())
                    drawLine(Color.White.copy(alpha = .55f), Offset(x,top), Offset(x,top+h), .7.dp.toPx())
                    drawLine(Color.Black.copy(alpha = .35f), Offset(left,y), Offset(left+w,y), 2.dp.toPx())
                    drawLine(Color.White.copy(alpha = .55f), Offset(left,y), Offset(left+w,y), .7.dp.toPx())
                }
            }
            if (histogram && analysis != null) HistogramScope(analysis.values, rgb,
                Modifier.align(Alignment.BottomStart).padding(10.dp))
            if (zebra && analysis != null) Text("ZEBRA ≥$zebraThreshold · ${(analysis.values.brightFraction*100).roundToInt()}%",
                color = Color.White, fontSize = 9.sp, modifier = Modifier.align(Alignment.BottomEnd)
                    .padding(8.dp).background(Color.Black.copy(alpha = .65f), RoundedCornerShape(4.dp)).padding(5.dp))
            if (unavailable) Text("监看辅助暂不可用", color = Color.LightGray, fontSize = 11.sp,
                modifier = Modifier.align(Alignment.BottomStart).background(Color.Black.copy(alpha = .7f)).padding(8.dp))
        }
    }
}

@Composable
private fun HistogramScope(values: MonitorAnalysis, rgb: Boolean, modifier: Modifier) {
    Column(modifier.width(156.dp).background(Color(0xC9101215), RoundedCornerShape(6.dp)).padding(7.dp)
        .testTag("monitor-histogram")) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(if (rgb) "RGB" else "LUMA", color = Color.White, fontSize = 9.sp)
            Text("预览", color = Color(0xFF9AA2AE), fontSize = 8.sp)
            Text("▲", color = if (values.clippedFraction > .001f) Color(0xFFFFCB45) else Color(0xFF667080), fontSize = 9.sp)
        }
        Canvas(Modifier.fillMaxWidth().height(52.dp).padding(vertical = 3.dp)) {
            for (step in 0..4) {
                val x = size.width * step/4
                drawLine(Color.White.copy(alpha = .13f), Offset(x,0f), Offset(x,size.height), .5.dp.toPx())
            }
            for (step in 0..2) {
                val y = size.height * step/2
                drawLine(Color.White.copy(alpha = .13f), Offset(0f,y), Offset(size.width,y), .5.dp.toPx())
            }
            val channels = if (rgb) listOf(values.red to Color(0xFFFF6378), values.green to Color(0xFF62DB9A),
                values.blue to Color(0xFF69A7FF)) else listOf(values.histogram to Color(0xFFEBEFF5))
            val peak = channels.maxOf { it.first.maxOrNull() ?: 1 }.coerceAtLeast(1).toFloat()
            channels.forEach { (bins, color) ->
                val path = Path().apply {
                    moveTo(0f,size.height)
                    bins.forEachIndexed { i, count ->
                        // Square-root display scaling preserves count ordering and reveals small peaks.
                        lineTo(i / 255f * size.width, size.height * (1f - sqrt(count / peak)))
                    }
                    lineTo(size.width,size.height); close()
                }
                drawPath(path, color.copy(alpha = if (rgb) .22f else .28f))
                drawPath(path, color.copy(alpha = .9f), style = Stroke(.9.dp.toPx()))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("0", fontSize = 8.sp, color = Color(0xFF9AA2AE))
            Text("通道触顶 ${(values.clippedFraction*100).roundToInt()}%", fontSize = 8.sp, color = Color(0xFF9AA2AE))
            Text("255", fontSize = 8.sp, color = Color(0xFF9AA2AE))
        }
    }
}
