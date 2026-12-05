package com.liuzh.z8transfer.core

import kotlin.math.abs

data class MonitorAnalysis(val histogram: IntArray, val overlay: IntArray, val brightFraction: Float,
    val red: IntArray, val green: IntArray, val blue: IntArray, val zebraMask: IntArray,
    val shadowFraction: Float, val clippedFraction: Float)

/** Display-referred preview RGB, never sensor/RAW exposure or an IRE measurement. */
fun analyzeMonitor(pixels: IntArray, width: Int, height: Int, zebra: Boolean, peaking: Boolean,
    zebraThreshold: Int = 235, edgeThreshold: Int = 38): MonitorAnalysis {
    require(width in 1..640 && height in 1..640 && pixels.size == width * height)
    require(zebraThreshold in 0..255 && edgeThreshold in 1..255)
    val histogram = IntArray(256)
    val red = IntArray(256); val green = IntArray(256); val blue = IntArray(256)
    val luminance = if (peaking) IntArray(pixels.size) else IntArray(0)
    val overlay = if (peaking) IntArray(pixels.size) else IntArray(0)
    val mask = if (zebra) IntArray(pixels.size) else IntArray(0)
    var bright = 0; var shadow = 0; var clipped = 0
    pixels.forEachIndexed { index, pixel ->
        val r = pixel ushr 16 and 255
        val g = pixel ushr 8 and 255
        val b = pixel and 255
        val value = (77 * r + 150 * g + 29 * b) ushr 8
        if (peaking) luminance[index] = value
        histogram[value]++; red[r]++; green[g]++; blue[b]++
        if (value <= 2) shadow++
        if (r == 255 || g == 255 || b == 255) clipped++
        if (value >= zebraThreshold) {
            bright++
            if (zebra) mask[index] = -1
        }
    }
    if (peaking && width > 2 && height > 2) {
        for (y in 1 until height - 1) for (x in 1 until width - 1) {
            val index = y * width + x
            // Sobel rejects isolated low-contrast changes more consistently than two single differences.
            val gx = -luminance[index-width-1] + luminance[index-width+1] - 2*luminance[index-1] +
                2*luminance[index+1] - luminance[index+width-1] + luminance[index+width+1]
            val gy = -luminance[index-width-1] - 2*luminance[index-width] - luminance[index-width+1] +
                luminance[index+width-1] + 2*luminance[index+width] + luminance[index+width+1]
            if ((abs(gx) + abs(gy)) / 4 >= edgeThreshold) overlay[index] = 0xE6FF5252.toInt()
        }
    }
    return MonitorAnalysis(histogram, overlay, bright.toFloat() / pixels.size, red, green, blue, mask,
        shadow.toFloat() / pixels.size, clipped.toFloat() / pixels.size)
}
