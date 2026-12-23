package com.liuzh.z8transfer.scoring

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.SystemClock
import org.json.JSONObject
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import java.security.MessageDigest

data class ScoreImage(val bitmap: Bitmap, val source: ScoreSource)

interface PhotoScoringEngine : AutoCloseable {
    fun evaluate(image: ScoreImage): PhotoScore
}

/** Single owner, single background thread. All per-image tensor and resize storage is reused. */
class NimaEngine(private val context: Context) : PhotoScoringEngine {
    private var interpreter: Interpreter? = null
    private var mapping: MappedByteBuffer? = null
    private val input = ByteBuffer.allocateDirect(224 * 224 * 3 * 4).order(ByteOrder.nativeOrder())
    private val output = arrayOf(FloatArray(10))
    private val pixels = IntArray(224 * 224)
    private val luminance = FloatArray(224 * 224)
    private val resized = Bitmap.createBitmap(224, 224, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(resized)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val destination = Rect(0, 0, 224, 224)

    private fun runtime(): Interpreter {
        interpreter?.let { return it }
        check(android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) { "离线评分需要后台线程" }
        val metadata = JSONObject(context.assets.open("scoring/nima_model.json").bufferedReader().use { it.readText() })
        val model = context.assets.openFd("scoring/nima_mobilenet_ava.tflite").use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).use { stream ->
                stream.channel.map(FileChannel.MapMode.READ_ONLY, descriptor.startOffset, descriptor.declaredLength)
            }
        }
        val digest = MessageDigest.getInstance("SHA-256").apply { update(model.duplicate()) }.digest()
            .joinToString("") { "%02x".format(it) }
        check(digest == metadata.getString("sha256")) { "离线评分模型完整性校验失败" }
        val options = Interpreter.Options().setNumThreads(2).setUseXNNPACK(true)
        val opened = Interpreter(model, options)
        try {
            check(opened.inputTensorCount == 1 && opened.outputTensorCount == 1)
            check(opened.getInputTensor(0).shape().contentEquals(intArrayOf(1, 224, 224, 3)))
            check(opened.getOutputTensor(0).shape().contentEquals(intArrayOf(1, 10)))
            check(opened.getInputTensor(0).dataType() == DataType.FLOAT32 && opened.getOutputTensor(0).dataType() == DataType.FLOAT32)
        } catch (error: Exception) { opened.close(); throw error }
        mapping = model
        interpreter = opened
        return opened
    }

    override fun evaluate(image: ScoreImage): PhotoScore {
        val engine = runtime()
        val bitmap = image.bitmap
        check(!bitmap.isRecycled && bitmap.width >= 32 && bitmap.height >= 32) { "预览太小，无法评分" }
        val started = SystemClock.elapsedRealtimeNanos()
        canvas.drawColor(android.graphics.Color.BLACK)
        canvas.drawBitmap(bitmap, null, destination, paint)
        resized.getPixels(pixels, 0, 224, 0, 0, 224, 224)
        input.clear()
        var dark = 0; var bright = 0
        for (index in pixels.indices) {
            val pixel = pixels[index]
            val r = (pixel shr 16) and 255; val g = (pixel shr 8) and 255; val b = pixel and 255
            input.putFloat(r / 127.5f - 1f); input.putFloat(g / 127.5f - 1f); input.putFloat(b / 127.5f - 1f)
            val light = .2126f * r + .7152f * g + .0722f * b
            luminance[index] = light
            if (light <= 8f) dark++
            if (light >= 250f) bright++
        }
        var sum = 0.0; var squares = 0.0; var count = 0
        for (y in 1 until 223 step 2) for (x in 1 until 223 step 2) {
            val i = y * 224 + x
            val laplacian = luminance[i - 1] + luminance[i + 1] + luminance[i - 224] + luminance[i + 224] - 4f * luminance[i]
            sum += laplacian; squares += laplacian.toDouble() * laplacian; count++
        }
        val detail = (squares / count - (sum / count).let { it * it }).coerceAtLeast(0.0).toFloat()
        input.rewind()
        val prepared = SystemClock.elapsedRealtimeNanos()
        engine.run(input, output)
        val ended = SystemClock.elapsedRealtimeNanos()
        val distribution = ratingDistribution(output[0])
        return PhotoScore(distribution.mean, distribution.deviation, dark.toFloat() / pixels.size,
            bright.toFloat() / pixels.size, detail, image.source, bitmap.width, bitmap.height,
            (ended - prepared) / 1_000_000f, (prepared - started) / 1_000_000f, System.currentTimeMillis())
    }

    override fun close() {
        interpreter?.close(); interpreter = null; mapping = null
        resized.recycle()
    }
}
