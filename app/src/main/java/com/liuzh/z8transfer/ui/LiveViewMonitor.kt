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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liuzh.z8transfer.core.LiveViewInfo
import com.liuzh.z8transfer.core.MonitorAnalysis
import com.liuzh.z8transfer.core.analyzeMonitor
import com.liuzh.z8transfer.core.liveFrameIsFresh
import com.liuzh.z8transfer.core.previewBounds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val MAX_SPATIAL_FRAME_LAG_MS = 500L

internal data class MonitorFrame(val bitmap: Bitmap, val number: Long, val receivedAt: Long,
    val info: LiveViewInfo? = null) {
    val width get() = bitmap.width
    val height get() = bitmap.height
}

internal data class MonitorOptions(val zebra: Boolean, val peaking: Boolean,
    val zebraThreshold: Int, val edgeThreshold: Int) {
    val spatial get() = zebra || peaking
}

internal data class PreviewAnalysis(val source: MonitorFrame, val values: MonitorAnalysis,
    val overlay: Bitmap?, val mask: Bitmap?)

internal suspend fun analyzePreview(source: MonitorFrame, options: MonitorOptions): PreviewAnalysis =
    withContext(Dispatchers.Default) {
        val factor = min(1f, (if (options.spatial) 512f else 256f) / maxOf(source.width, source.height))
        val width = (source.width * factor).roundToInt().coerceAtLeast(1)
        val height = (source.height * factor).roundToInt().coerceAtLeast(1)
        val sample = source.bitmap.scale(width, height, true)
        val pixels = IntArray(width * height)
        try { sample.getPixels(pixels, 0, width, 0, 0, width, height) }
        finally { if (sample !== source.bitmap) sample.recycle() }
        val values = analyzeMonitor(pixels, width, height, options.zebra, options.peaking,
            options.zebraThreshold, options.edgeThreshold)
        PreviewAnalysis(source, values,
            if (options.peaking) Bitmap.createBitmap(values.overlay, width, height, Bitmap.Config.ARGB_8888) else null,
            if (options.zebra) Bitmap.createBitmap(values.zebraMask, width, height, Bitmap.Config.ARGB_8888) else null)
    }

@Composable
internal fun LiveViewMonitor(frame: MonitorFrame?, histogram: Boolean, zebra: Boolean, peaking: Boolean,
    grid: Boolean, modifier: Modifier = Modifier, rgb: Boolean = false, zebraThreshold: Int = 235,
    edgeThreshold: Int = 38, fresh: Boolean, now: Long,
    analyze: suspend (MonitorFrame, MonitorOptions) -> PreviewAnalysis = ::analyzePreview,
    content: @Composable (MonitorFrame) -> Unit = {}) {
    val latest by rememberUpdatedState(frame)
    val options = MonitorOptions(zebra, peaking, if (zebra) zebraThreshold else 235, if (peaking) edgeThreshold else 38)
    val geometry = frame?.info?.geometry
    val shouldAnalyze = fresh && frame != null && (histogram || options.spatial)
    // Reset synchronously on pause, view/size changes, or new analysis settings.
    val analysisState = remember(shouldAnalyze, options, frame?.width, frame?.height, geometry) {
        mutableStateOf<PreviewAnalysis?>(null)
    }
    var unavailable by remember(analysisState) { mutableStateOf(false) }

    // One analysis at a time. Keep only the newest pending frame while analysis is busy.
    LaunchedEffect(analysisState, analyze) {
        if (!shouldAnalyze) return@LaunchedEffect
        snapshotFlow { latest }.filterNotNull().conflate().collect { snapshot ->
            try {
                analysisState.value = analyze(snapshot, options)
                unavailable = false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A failed frame should not flash the last valid result off and back on.
                unavailable = true
            }
            if (!options.spatial) delay(200)
        }
    }

    Box(modifier, contentAlignment = Alignment.Center) {
        if (frame != null) {
            val analysis = analysisState.value?.takeIf { result ->
                liveFrameIsFresh(fresh, true, result.source.receivedAt, now) &&
                    result.source.number <= frame.number && result.source.receivedAt <= frame.receivedAt
            }
            val spatialAnalysis = analysis?.takeIf {
                options.spatial && frame.receivedAt - it.source.receivedAt <= MAX_SPATIAL_FRAME_LAG_MS
            }
            // Advance overlays and source together. If analysis stalls, prefer a responsive preview.
            val display = spatialAnalysis?.source ?: frame
            val image = remember(display.bitmap) { display.bitmap.asImageBitmap() }
            Image(image, "相机实时取景", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            spatialAnalysis?.mask?.let { ZebraLayer(it, display.width, display.height) }
            spatialAnalysis?.overlay?.let { PeakingLayer(it, display.width, display.height) }
            if (grid) GridLayer(display.width, display.height)
            if (histogram && analysis != null) HistogramScope(analysis.values, rgb,
                Modifier.align(Alignment.BottomStart).padding(10.dp))
            if (zebra && spatialAnalysis != null) Text("ZEBRA ≥$zebraThreshold · ${(spatialAnalysis.values.brightFraction*100).roundToInt()}%",
                color = Color.White, fontSize = 9.sp, modifier = Modifier.align(Alignment.BottomEnd)
                    .padding(8.dp).background(Color.Black.copy(alpha = .65f), RoundedCornerShape(4.dp)).padding(5.dp))
            if (unavailable && (analysis == null || options.spatial && spatialAnalysis == null)) {
                Text("监看辅助暂不可用", color = Color.LightGray, fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.BottomEnd).background(Color.Black.copy(alpha = .7f)).padding(8.dp))
            }
            content(display)
        }
    }
}

@Composable
private fun ZebraLayer(mask: Bitmap, width: Int, height: Int) {
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    val maskPaint = remember { Paint(Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    } }
    Canvas(Modifier.fillMaxSize().testTag("monitor-zebra")) {
        val (left, top, w, h) = previewBounds(size.width, size.height, width, height)
        val bounds = RectF(left, top, left + w, top + h)
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val save = native.saveLayer(bounds, null)
            native.clipRect(bounds)
            // Draw stripes at screen density so resizing preserves their spacing.
            paint.color = 0xB3FFFFFF.toInt()
            paint.strokeWidth = 3.dp.toPx()
            native.drawRect(bounds, paint)
            paint.color = 0xCC111111.toInt()
            var x = left - h
            while (x < left + w) {
                native.drawLine(x, top + h, x + h, top, paint)
                x += 8.dp.toPx()
            }
            native.drawBitmap(mask, null, bounds, maskPaint)
            native.restoreToCount(save)
        }
    }
}

@Composable
private fun PeakingLayer(overlay: Bitmap, width: Int, height: Int) {
    val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
    Canvas(Modifier.fillMaxSize().testTag("monitor-overlay").semantics { contentDescription = "峰值对焦叠层" }) {
        val (left, top, w, h) = previewBounds(size.width, size.height, width, height)
        val bounds = RectF(left, top, left + w, top + h)
        drawIntoCanvas { it.nativeCanvas.drawBitmap(overlay, null, bounds, paint) }
    }
}

@Composable
private fun GridLayer(width: Int, height: Int) {
    Canvas(Modifier.fillMaxSize().testTag("monitor-grid")) {
        val (left, top, w, h) = previewBounds(size.width, size.height, width, height)
        for (part in 1..2) {
            val x = left + w * part / 3
            val y = top + h * part / 3
            drawLine(Color.Black.copy(alpha = .35f), Offset(x, top), Offset(x, top + h), 2.dp.toPx())
            drawLine(Color.White.copy(alpha = .55f), Offset(x, top), Offset(x, top + h), .7.dp.toPx())
            drawLine(Color.Black.copy(alpha = .35f), Offset(left, y), Offset(left + w, y), 2.dp.toPx())
            drawLine(Color.White.copy(alpha = .55f), Offset(left, y), Offset(left + w, y), .7.dp.toPx())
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
