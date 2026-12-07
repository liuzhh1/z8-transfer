package com.liuzh.z8transfer.core

import kotlin.math.abs
import kotlin.math.roundToInt

/** Normalized coordinates in the displayed (possibly rotated) JPEG, never in its letterbox. */
data class FocusPoint(val x: Float, val y: Float) {
    val valid: Boolean get() = x.isFinite() && y.isFinite() && x in 0f..1f && y in 0f..1f
}

/** Nikon full-image coordinates and the visible crop supplied with this exact frame. */
data class LiveViewGeometry(val jpegWidth: Int, val jpegHeight: Int, val wholeWidth: Int,
    val wholeHeight: Int, val displayWidth: Int, val displayHeight: Int,
    val centerX: Int, val centerY: Int, val rotation: Int = 0) {
    val left: Float get() = centerX - displayWidth / 2f
    val top: Float get() = centerY - displayHeight / 2f
    fun cameraPoint(point: FocusPoint): Pair<Int, Int> {
        require(point.valid) { "对焦位置无效" }
        val raw = when (rotation) {
            90 -> FocusPoint(point.y, 1f - point.x)
            270 -> FocusPoint(1f - point.y, point.x)
            else -> point
        }
        return (left + raw.x * displayWidth).roundToInt().coerceIn(0, wholeWidth - 1) to
            (top + raw.y * displayHeight).roundToInt().coerceIn(0, wholeHeight - 1)
    }
    fun displayPoint(x: Float, y: Float): FocusPoint {
        val u = (x - left) / displayWidth; val v = (y - top) / displayHeight
        return when (rotation) {
            90 -> FocusPoint(1f - v, u)
            270 -> FocusPoint(v, 1f - u)
            else -> FocusPoint(u, v)
        }
    }
}

data class LiveViewInfo(val geometry: LiveViewGeometry, val area: FocusRegion? = null)
enum class FocusRequestPhase { SENDING, ACCEPTED, FAILED }
data class FocusRequest(val point: FocusPoint, val geometry: LiveViewGeometry, val phase: FocusRequestPhase)

/** UI ticker and frame delivery are independent. A new frame can be newer than the last tick. */
fun liveFrameIsFresh(live: Boolean, hasFrame: Boolean, receivedAt: Long, now: Long): Boolean =
    live && hasFrame && (now - receivedAt).coerceAtLeast(0) < 2500

/** The same centered ContentScale.Fit rectangle used by the monitor. */
data class PreviewBounds(val left: Float, val top: Float, val width: Float, val height: Float) {
    fun point(x: Float, y: Float): FocusPoint? {
        if (!x.isFinite() || !y.isFinite() || width <= 0 || height <= 0 ||
            x < left || x > left + width || y < top || y > top + height) return null
        return FocusPoint((x-left)/width,(y-top)/height)
    }
}
fun previewBounds(width: Float, height: Float, imageWidth: Int, imageHeight: Int): PreviewBounds {
    if (!width.isFinite() || !height.isFinite() || width <= 0 || height <= 0 || imageWidth <= 0 || imageHeight <= 0)
        return PreviewBounds(0f,0f,0f,0f)
    val factor = minOf(width/imageWidth,height/imageHeight)
    val w = imageWidth*factor; val h = imageHeight*factor
    return PreviewBounds((width-w)/2,(height-h)/2,w,h)
}

/** Read the common Nikon display-information layout, independently of JPEG extraction.
 * Sources/offsets: digiCamControl NikonD500Base and DslrDashboard PtpLiveViewObject.
 * Only recognized header sizes + matching JPEG SOF dimensions enable coordinates. Unknown layouts
 * retain monitoring, never fall back to using JPEG pixels as Nikon full-image coordinates.
 * A returned AF rectangle is position telemetry, NOT proof of optical focus.
 */
fun liveViewInfo(payload: ByteArray, jpeg: ByteArray): LiveViewInfo? {
    val header = payload.size.let {
        (0..minOf(it - 4, 65535)).firstOrNull { p ->
            payload[p] == (-1).toByte() && payload[p + 1] == 0xd8.toByte() && payload[p + 2] == (-1).toByte()
        }
    } ?: return null
    val offset = when (header) {
        64, 128 -> 0
        384, 1024 -> 8
        else -> return null
    }
    if (header < offset + 44) return null
    val dimensions = jpegDimensions(jpeg) ?: return null
    fun u16(p: Int): Int = (payload[p].toInt() and 255) * 256 + (payload[p + 1].toInt() and 255)
    val jw = u16(offset); val jh = u16(offset + 2)
    if (jw != dimensions.first || jh != dimensions.second) return null
    val ww = u16(offset + 4); val wh = u16(offset + 6)
    val dw = u16(offset + 8); val dh = u16(offset + 10)
    val cx = u16(offset + 12); val cy = u16(offset + 14)
    if (ww !in 1..32767 || wh !in 1..32767 || dw !in 1..ww || dh !in 1..wh ||
        cx * 2 < dw || cy * 2 < dh || cx * 2 + dw > ww * 2 || cy * 2 + dh > wh * 2) return null
    // Cropped/zoomed views must preserve the JPEG aspect. Allow integer rounding, not guessed crops.
    if (abs(jw.toDouble() / jh - dw.toDouble() / dh) > .02) return null
    val rotation = when (payload[offset + 29].toInt() and 255) { 0 -> 0; 1 -> 270; 2 -> 90; else -> return null }
    val geometry = LiveViewGeometry(jw,jh,ww,wh,dw,dh,cx,cy,rotation)
    val aw = u16(offset + 16); val ah = u16(offset + 18)
    val ax = u16(offset + 20); val ay = u16(offset + 22)
    val area = if (aw in 1..ww && ah in 1..wh && ax in 0 until ww && ay in 0 until wh) {
        val corners = listOf(geometry.displayPoint(ax - aw/2f, ay - ah/2f),
            geometry.displayPoint(ax + aw/2f, ay + ah/2f))
        val l = corners.minOf { it.x }.coerceIn(0f,1f); val r = corners.maxOf { it.x }.coerceIn(0f,1f)
        val t = corners.minOf { it.y }.coerceIn(0f,1f); val b = corners.maxOf { it.y }.coerceIn(0f,1f)
        if (l < r && t < b) FocusRegion(l,t,r,b,false) else null
    } else null
    return LiveViewInfo(geometry,area)
}

/** Size/coordinate diagnostics only; never retain image bytes in the capability report. */
fun liveViewFocusDiagnostics(payload: ByteArray, jpeg: ByteArray): String {
    val header = (0..minOf(payload.size-4,65535)).firstOrNull { p ->
        payload[p] == (-1).toByte() && payload[p+1] == 0xd8.toByte() && payload[p+2] == (-1).toByte()
    }
    val offset = if (header in listOf(384,1024)) 8 else 0
    val fields = if (header in listOf(64,128,384,1024)) (0..11).map {
        val p = offset+it*2; (payload[p].toInt() and 255)*256+(payload[p+1].toInt() and 255)
    }.joinToString(",") else "未知布局"
    return "前缀=$header 字节；JPEG=${jpegDimensions(jpeg)}；尺寸/中心/区域字段=$fields"
}

/** SOF dimensions without a bitmap allocation, with bounds on every JPEG segment. */
internal fun jpegDimensions(jpeg: ByteArray): Pair<Int, Int>? {
    var p = 2
    while (p + 3 < jpeg.size) {
        if (jpeg[p].toInt() and 255 != 255) return null
        while (p < jpeg.size && jpeg[p].toInt() and 255 == 255) p++
        if (p + 2 >= jpeg.size) return null
        val marker = jpeg[p++].toInt() and 255
        if (marker == 0xda || marker == 0xd9) return null
        if (marker == 1 || marker in 0xd0..0xd8) continue
        val length = (jpeg[p].toInt() and 255) * 256 + (jpeg[p + 1].toInt() and 255)
        if (length < 2 || length > jpeg.size - p) return null
        if (marker in setOf(0xc0,0xc1,0xc2) && length >= 8) {
            val h = (jpeg[p + 3].toInt() and 255) * 256 + (jpeg[p + 4].toInt() and 255)
            val w = (jpeg[p + 5].toInt() and 255) * 256 + (jpeg[p + 6].toInt() and 255)
            return if (w in 1..8192 && h in 1..8192) w to h else null
        }
        p += length
    }
    return null
}
