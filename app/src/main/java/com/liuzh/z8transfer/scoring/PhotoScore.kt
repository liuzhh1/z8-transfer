package com.liuzh.z8transfer.scoring

import androidx.compose.runtime.Immutable
import com.liuzh.z8transfer.core.CameraPhoto
import com.liuzh.z8transfer.core.PhotoKind
import java.util.Locale
import kotlin.math.sqrt

/** Includes preprocessing and diagnostics so older cached results cannot silently change meaning. */
const val SCORE_PIPELINE_VERSION = "nima-ava-rgb-v1-quality-v1"

enum class ScoreSource(val label: String, val rank: Int) {
    THUMBNAIL("缩略图粗评", 0), PREVIEW("预览评分", 1),
}

@Immutable
data class PhotoScore(
    val aesthetic: Float,
    val deviation: Float,
    val darkFraction: Float,
    val brightFraction: Float,
    val detailVariance: Float,
    val source: ScoreSource,
    val width: Int,
    val height: Int,
    val inferenceMs: Float,
    val preparationMs: Float,
    val evaluatedAt: Long,
) {
    val label: String = String.format(Locale.ROOT, "%.1f", aesthetic)
    val displayedAesthetic: Float = label.toFloat()
    val advice: String = buildList {
        if (brightFraction >= .20f) add("高亮区域较多")
        if (darkFraction >= .45f) add("暗部占比较高")
        if (source == ScoreSource.PREVIEW && minOf(width, height) >= 384 && detailVariance < 30f)
            add("细节较少，建议放大核对")
        if (isEmpty()) add("可结合主体和拍摄意图进一步挑选")
    }.joinToString("；")
}

data class RatingDistribution(val mean: Float, val deviation: Float)

/** A distribution is subjective disagreement, not a calibrated probability that a photo is good. */
fun ratingDistribution(values: FloatArray): RatingDistribution {
    require(values.size == 10 && values.all { it.isFinite() && it >= 0f }) { "评分模型输出无效" }
    val sum = values.sum().toDouble()
    require(sum > 0.0 && sum.isFinite()) { "评分模型没有返回有效分布" }
    val mean = values.indices.sumOf { (it + 1) * values[it].toDouble() / sum }
    val variance = values.indices.sumOf { (it + 1 - mean).let { d -> d * d * values[it] / sum } }
    return RatingDistribution(mean.toFloat().coerceIn(1f, 10f), sqrt(variance.coerceAtLeast(0.0)).toFloat())
}

data class PhotoScoreTarget(val photo: CameraPhoto, val aliases: List<String>)

/** Build the RAW/JPEG lookup once, rather than searching the whole card for every photo. */
fun photoScorePlan(requested: List<CameraPhoto>, all: List<CameraPhoto>): List<PhotoScoreTarget> {
    data class PairKey(val camera: String, val volume: String, val storage: Int, val folder: String, val stem: String)
    fun key(photo: CameraPhoto) = PairKey(photo.cameraIdentity, photo.storageIdentity, photo.storageId,
        photo.folder, photo.name.substringBeforeLast('.').lowercase(Locale.ROOT))
    val jpegs = HashMap<PairKey, CameraPhoto>()
    all.forEach { if (it.kind == PhotoKind.JPEG) jpegs.putIfAbsent(key(it), it) }
    val pairedAliases = HashMap<PairKey, MutableList<String>>()
    all.forEach { if (it.kind == PhotoKind.RAW || it.kind == PhotoKind.JPEG)
        pairedAliases.getOrPut(key(it)) { ArrayList(2) }.add(it.importKey) }
    val grouped = LinkedHashMap<String, Pair<CameraPhoto, LinkedHashSet<String>>>()
    requested.forEach { photo ->
        if (!photo.kind.isPhoto) return@forEach
        val target = if (photo.kind == PhotoKind.RAW) jpegs[key(photo)] ?: photo else photo
        val group = grouped.getOrPut(target.importKey) { target to linkedSetOf() }
        group.second.add(photo.importKey)
        group.second.add(target.importKey)
        if (target.kind == PhotoKind.JPEG) pairedAliases[key(target)]?.let(group.second::addAll)
    }
    return grouped.values.map { PhotoScoreTarget(it.first, it.second.toList()) }
}

/** The statistics window stays bounded even for a full card of files. */
class InferenceTimings(private val capacity: Int = 128) {
    private val samples = FloatArray(capacity.also { require(it > 0) })
    private var count = 0
    private var next = 0
    fun add(value: Float) {
        if (!value.isFinite() || value < 0f) return
        samples[next] = value
        next = (next + 1) % capacity
        count = minOf(count + 1, capacity)
    }
    fun percentiles(): Pair<Float?, Float?> {
        if (count == 0) return null to null
        val sorted = samples.copyOf(count).apply { sort() }
        fun at(fraction: Float) = sorted[(kotlin.math.ceil(count * fraction).toInt() - 1).coerceIn(0, count - 1)]
        return at(.5f) to at(.95f)
    }
}
