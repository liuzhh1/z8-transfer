package com.liuzh.z8transfer.core

import kotlin.math.roundToLong

/** Only camera-advertised stops are used. Large scalar ranges stay lazy and exact. */
class ParameterScale(private val parameter: ShootingParameter) {
    private val range = parameter.manualRange
    private val choices = parameter.options.let { values ->
        when (parameter.setting) {
            ShootingSetting.SHUTTER, ShootingSetting.VIDEO_SHUTTER -> values.sortedByDescending { value ->
                if (parameter.property?.code in setOf(0xd100, 0xd1a8))
                    (value shr 16).toDouble() / (value and 0xffff).coerceAtLeast(1)
                else value / 10000.0
            }
            ShootingSetting.ISO, ShootingSetting.VIDEO_ISO -> values.sortedWith(compareBy<Long> { it == 0xffffL }.thenBy { it })
            else -> values.sorted()
        }
    }
    val count: Int = if (range != null) {
        val n = if (range.step > 0) (range.max-range.min)/range.step+1 else 1
        require(n in 1..Int.MAX_VALUE.toLong()) { "相机数值范围过大" }
        n.toInt()
    } else choices.size
    fun valueAt(index: Int): Long {
        require(index in 0 until count)
        return if (range != null) range.min + index.toLong()*range.step else choices[index]
    }
    fun indexOf(value: Long): Int {
        if (count == 0) return 0
        return if (range != null) {
            if (range.step == 0L) 0 else ((value-range.min).toDouble()/range.step).roundToLong().coerceIn(0,count.toLong()-1).toInt()
        } else choices.indexOf(value).takeIf { it >= 0 } ?: choices.indices.minBy { kotlin.math.abs(choices[it].toDouble()-value) }
    }
}

fun ShootingSetting.usesRuler(): Boolean = this in setOf(ShootingSetting.SHUTTER, ShootingSetting.APERTURE,
    ShootingSetting.ISO, ShootingSetting.EXPOSURE, ShootingSetting.FLASH_COMPENSATION, ShootingSetting.COLOR_TEMPERATURE,
    ShootingSetting.VIDEO_SHUTTER, ShootingSetting.VIDEO_APERTURE, ShootingSetting.VIDEO_ISO,
    ShootingSetting.VIDEO_EXPOSURE, ShootingSetting.VIDEO_KELVIN, ShootingSetting.BURST_COUNT, ShootingSetting.SELF_TIMER_COUNT)
