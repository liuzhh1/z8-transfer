package com.liuzh.z8transfer.scoring

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import com.liuzh.z8transfer.core.CameraPhoto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

data class ScoringProgress(
    val running: Boolean = false,
    val total: Int = 0,
    val completed: Int = 0,
    val cached: Int = 0,
    val inferred: Int = 0,
    val unavailable: Int = 0,
    val paused: String? = null,
    val currentName: String = "",
    val message: String = "照片评分完全在手机本地完成",
    val error: String? = null,
    val p50Ms: Float? = null,
    val p95Ms: Float? = null,
)

/**
 * One worker, one in-flight image, no bitmap queue. TensorFlow never runs on the UI thread.
 * The observable map invalidates individual tile readers; it is never copied after each result.
 */
@Stable
class PhotoScoringController(
    context: Context,
    private val scope: CoroutineScope,
    availability: Flow<String?>,
    private val imageProvider: suspend (CameraPhoto, Boolean) -> ScoreImage?,
    private val engineFactory: () -> PhotoScoringEngine = { NimaEngine(context.applicationContext) },
    workerDispatcher: CoroutineDispatcher? = null,
    private val publicationDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val identityOverride: String? = null,
    private val databaseName: String = "photo-scores.db",
) : AutoCloseable {
    private val app = context.applicationContext
    private val ownedWorker = if (workerDispatcher == null) Executors.newSingleThreadExecutor { task ->
        Thread(task, "z8-photo-score").apply { priority = Thread.MIN_PRIORITY; isDaemon = true }
    }.asCoroutineDispatcher() else null
    private val worker = workerDispatcher ?: checkNotNull(ownedWorker)
    private val interactionBusy = MutableStateFlow(false)
    private val gate = combine(availability, interactionBusy) { reason, interacting ->
        reason ?: if (interacting) "正在浏览照片，稍后继续" else null
    }.stateIn(scope, SharingStarted.Eagerly, "准备评分")
    private val mutableProgress = MutableStateFlow(ScoringProgress())
    val progress = mutableProgress.asStateFlow()
    private val mutableRevision = MutableStateFlow(0)
    val completedRevision = mutableRevision.asStateFlow()
    private val results = mutableStateMapOf<String, PhotoScore>()
    private val generation = AtomicLong()
    @Volatile private var job: Job? = null
    @Volatile private var loadJob: Job? = null
    @Volatile private var releaseJob: Job? = null
    private var engine: PhotoScoringEngine? = null
    private val storeDelegate = lazy(LazyThreadSafetyMode.NONE) {
        val identity = identityOverride ?: JSONObject(app.assets.open("scoring/nima_model.json").bufferedReader().use { it.readText() })
            .getString("sha256") + ":" + SCORE_PIPELINE_VERSION
        PhotoScoreStore(app, identity, databaseName)
    }
    private val store by storeDelegate

    fun score(photo: CameraPhoto): PhotoScore? = results[photo.importKey]
    fun snapshot(): Map<String, PhotoScore> = results.toMap()
    fun setInteractionBusy(value: Boolean) { interactionBusy.value = value }

    private suspend fun publishEntries(values: Map<String, PhotoScore>) {
        values.entries.chunked(256).forEach { entries ->
            withContext(publicationDispatcher) { results.putAll(entries.associate { it.key to it.value }) }
        }
    }

    fun prepare(photos: List<CameraPhoto>) {
        if (job?.isActive == true) return
        loadJob?.cancel()
        loadJob = scope.launch(worker) {
            try {
                val keys = photos.asSequence().filter { it.kind.isPhoto }.map { it.importKey }.toSet()
                val cached = store.read(keys)
                val old = withContext(publicationDispatcher) { results.toMap() }
                old.keys.filter { it !in keys }.chunked(256).forEach { obsolete ->
                    withContext(publicationDispatcher) { obsolete.forEach(results::remove) }
                }
                publishEntries(cached)
                withContext(publicationDispatcher) { mutableRevision.value++ }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { mutableProgress.value = mutableProgress.value.copy(error = "无法读取已保存的评分，可重新尝试评分") }
        }
    }

    fun start(requested: List<CameraPhoto>, all: List<CameraPhoto>, readMissing: Boolean): Boolean =
        startInternal(requested, all, readMissing, null)

    fun scorePreview(photo: CameraPhoto, bitmap: Bitmap, all: List<CameraPhoto>): Boolean =
        startInternal(listOf(photo), all, false, ScoreImage(bitmap,
            if (minOf(bitmap.width, bitmap.height) >= 384) ScoreSource.PREVIEW else ScoreSource.THUMBNAIL))

    private fun startInternal(requested: List<CameraPhoto>, all: List<CameraPhoto>, readMissing: Boolean, override: ScoreImage?): Boolean {
        if (job?.isActive == true || requested.none { it.kind.isPhoto }) return false
        releaseJob?.cancel()
        val token = generation.incrementAndGet()
        mutableProgress.value = ScoringProgress(running = true, message = "准备离线评分…")
        job = scope.launch(worker) {
            loadJob?.join()
            val pending = LinkedHashMap<String, PhotoScore>()
            val pendingUi = LinkedHashMap<String, PhotoScore>()
            val timings = InferenceTimings()
            var current = ScoringProgress(running = true)
            var lastPublished = 0L
            var lastFlushed = SystemClock.elapsedRealtime()
            var lastUi = lastFlushed
            var stopped = false
            var failure: String? = null
            fun publish(force: Boolean = false) {
                val now = SystemClock.elapsedRealtime()
                if (generation.get() == token && (force || now - lastPublished >= 250)) {
                    val (median, p95) = timings.percentiles()
                    mutableProgress.value = current.copy(p50Ms = median, p95Ms = p95)
                    lastPublished = now
                }
            }
            fun flush() {
                if (pending.isNotEmpty()) { store.write(pending); pending.clear() }
                lastFlushed = SystemClock.elapsedRealtime()
            }
            suspend fun flushUi(force: Boolean = false) {
                val now = SystemClock.elapsedRealtime()
                if (pendingUi.isNotEmpty() && (force || pendingUi.size >= 256 || now - lastUi >= 250)) {
                    publishEntries(pendingUi.toMap())
                    pendingUi.clear()
                    lastUi = now
                }
            }
            suspend fun waitForAvailability() {
                var pauseRelease: Job? = null
                try {
                    gate.first { reason ->
                        val changed = current.paused != reason
                        current = current.copy(paused = reason)
                        publish(changed)
                        if (reason != null && pauseRelease == null) pauseRelease = scope.launch(worker) {
                            delay(5_000); releaseEngine()
                        }
                        reason == null
                    }
                } finally { pauseRelease?.cancel() }
                ensureActive()
            }
            try {
                val targets = photoScorePlan(requested, all)
                current = current.copy(total = targets.size, message = "离线评分中；RAW/JPEG 配对只计算一次")
                publish(true)
                val persisted = store.read(targets.flatMap { it.aliases })
                publishEntries(persisted)
                for (target in targets) {
                    ensureActive()
                    waitForAvailability()
                    current = current.copy(currentName = target.photo.name)
                    val cached = target.aliases.mapNotNull(persisted::get).maxWithOrNull(
                        compareBy<PhotoScore> { it.source.rank }.thenBy { it.width.toLong() * it.height })
                    val canReuse = cached != null && (override == null ||
                        cached.source.rank >= override.source.rank && cached.width.toLong() * cached.height >= override.bitmap.width.toLong() * override.bitmap.height)
                    if (canReuse) {
                        target.aliases.forEach { alias ->
                            if (persisted[alias] != cached) {
                                pendingUi[alias] = checkNotNull(cached)
                                pending[alias] = cached
                            }
                        }
                        flushUi()
                        current = current.copy(completed = current.completed + 1, cached = current.cached + 1)
                        publish()
                        if (pending.size >= 256) flush()
                        continue
                    }
                    val image = override ?: imageProvider(target.photo, readMissing)
                    ensureActive()
                    if (image == null) {
                        current = current.copy(completed = current.completed + 1, unavailable = current.unavailable + 1)
                        publish()
                        continue
                    }
                    waitForAvailability()
                    val runtime = engine ?: engineFactory().also { engine = it }
                    val score = runtime.evaluate(image)
                    ensureActive()
                    timings.add(score.inferenceMs)
                    target.aliases.forEach { pending[it] = score }
                    target.aliases.forEach { pendingUi[it] = score }
                    flushUi()
                    current = current.copy(completed = current.completed + 1, inferred = current.inferred + 1)
                    publish()
                    if (pending.size >= 16 || SystemClock.elapsedRealtime() - lastFlushed >= 1000) flush()
                }
            } catch (cancelled: CancellationException) { stopped = true; throw cancelled }
            catch (error: Exception) { failure = "离线评分失败：${error.message ?: error.javaClass.simpleName}" }
            catch (_: LinkageError) { failure = "当前设备无法加载离线评分运行库" }
            catch (_: OutOfMemoryError) { failure = "手机内存不足，本次评分已停止" }
            finally {
                withContext(NonCancellable) {
                    flushUi(true)
                    try { flush(); store.prune() }
                    catch (_: Exception) { failure = failure ?: "部分评分未能保存，可稍后重新评分" }
                    if (generation.get() == token) {
                        val (median, p95) = timings.percentiles()
                        mutableProgress.value = current.copy(running = false, paused = null,
                            message = if (stopped) "已停止，完成的评分已保留" else if (failure != null) "评分已结束" else
                                "已完成 ${current.completed} 组 · 新评分 ${current.inferred} · 复用 ${current.cached} · 无预览 ${current.unavailable}",
                            error = failure, p50Ms = median, p95Ms = p95)
                    }
                    withContext(publicationDispatcher) { mutableRevision.value++ }
                }
                releaseJob = scope.launch(worker) { delay(30_000); if (job?.isActive != true) releaseEngine() }
            }
        }
        return true
    }

    fun cancel() { job?.cancel() }

    fun releaseMemory() {
        cancel(); loadJob?.cancel(); releaseJob?.cancel()
        scope.launch(worker) { job?.join(); releaseEngine() }
    }

    private fun releaseEngine() { engine?.close(); engine = null }

    override fun close() {
        cancel(); loadJob?.cancel(); releaseJob?.cancel()
        scope.launch(NonCancellable + worker) {
            job?.join(); loadJob?.join(); releaseEngine()
            if (storeDelegate.isInitialized()) store.close()
        }.invokeOnCompletion { ownedWorker?.close() }
    }
}
