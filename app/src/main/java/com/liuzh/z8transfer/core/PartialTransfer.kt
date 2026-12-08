package com.liuzh.z8transfer.core

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.OutputStream

internal const val PARTIAL_CHUNK = 4 * 1024 * 1024
internal fun partialOperation(operations: Set<Int>, size: Long): Int? = when {
    size <= 0 -> null
    0x9431 in operations -> 0x9431 // Nikon GetPartialObjectEx, explicit 64-bit offset.
    size <= 0xffffffffL && 0x101b in operations -> 0x101b
    else -> null
}
internal fun partialParameters(operation: Int, handle: Int, offset: Long, count: Int): IntArray =
    if (operation == 0x9431) intArrayOf(handle, offset.toInt(), (offset ushr 32).toInt(), count, 0)
    else { require(operation == 0x101b && offset in 0..0xffffffffL); intArrayOf(handle, offset.toInt(), count) }

/** A checkpoint advances only after a complete, successful protocol response and fsync. */
internal suspend fun copyPartial(photo: CameraPhoto, destination: OriginalDestination, output: OutputStream,
    progress: (Long) -> Unit, read: (Long, Int, (ByteArray, Int, Int) -> Unit) -> Unit) {
    require(photo.size > 0 && destination.resumeOffset in 0..photo.size)
    var offset = destination.resumeOffset
    progress(offset)
    while (offset < photo.size) {
        currentCoroutineContext().ensureActive()
        val count = minOf(PARTIAL_CHUNK.toLong(), photo.size-offset).toInt()
        var received = 0
        read(offset, count) { buffer, start, length ->
            check(length >= 0 && received.toLong() + length <= count) { "相机分段数据超出请求范围" }
            output.write(buffer, start, length); received += length
        }
        check(received == count) { "相机分段数据不完整：$received / $count" }
        output.flush(); offset += count
        if (destination.supportsResume) destination.checkpoint(offset)
        progress(offset)
    }
}
