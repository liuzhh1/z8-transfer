package com.liuzh.z8transfer.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.FileDescriptor

/** USB and Wi-Fi implementations share this transport contract. */
interface CameraTransport {
    val sessionId: String
    val displayName: String
    val diagnostics: String
    val attached: Boolean
    val usbDeviceId: Int? get() = null
    val remoteControl: RemoteCamera? get() = null
    val remoteUnavailableReason: String get() = "当前连接未开放遥控拍照和实时取景"
    val supportsDeletion: Boolean get() = false
    val connectionLabel: String get() = "USB"
    val deletionUnavailableReason: String get() = "当前相机连接未声明支持删除"
    suspend fun scan(onBatch: (List<CameraPhoto>) -> Unit, onExamined: (Int) -> Unit)
    suspend fun scan(filter: PhotoScanFilter, onBatch: (List<CameraPhoto>) -> Unit, onExamined: (Int) -> Unit) =
        scan({ batch -> batch.filter(filter::matches).takeIf { it.isNotEmpty() }?.let(onBatch) }, onExamined)
    suspend fun thumbnail(photo: CameraPhoto): ByteArray?
    fun canResume(photo: CameraPhoto): Boolean = false
    suspend fun copyOriginal(photo: CameraPhoto, destination: OriginalDestination, progress: (Long) -> Unit)
    suspend fun deleteOriginal(photo: CameraPhoto) { error("当前连接不支持删除相机文件") }
    fun markDetached()
    suspend fun close()
}

interface OriginalDestination : Closeable {
    val fileDescriptor: FileDescriptor
    fun size(): Long
    val supportsResume: Boolean get() = false
    val resumeOffset: Long get() = 0
    fun reset() { check(resumeOffset == 0L) }
    fun checkpoint(bytes: Long) = Unit
    suspend fun preservePartial() = rollback()
    /** Publish a complete file; journaled publication failures must remain recoverable. */
    suspend fun commit(): String
    suspend fun rollback()
}

interface ImportStore {
    /** Only return an existing URI after checking the local bytes still exist. */
    suspend fun existing(photo: CameraPhoto): String?
    suspend fun begin(photo: CameraPhoto): OriginalDestination
}

class TransferEngine(private val store: ImportStore, private val nanoTime: () -> Long = System::nanoTime) {
    suspend fun run(
        source: CameraTransport,
        photos: List<CameraPhoto>,
        shouldStop: () -> Boolean,
        onProgress: (TransferProgress) -> Unit,
    ): TransferProgress {
        val unique = photos.distinctBy { it.key }
        val batchStarted = nanoTime()
        val outcomes = mutableListOf<TransferOutcome>()
        var state = TransferProgress(running = true, totalFiles = unique.size)
        var publishedOutcomes: List<TransferOutcome> = emptyList()
        var lastPublished = 0L
        var totals = OutcomeTotals()
        fun emit(force: Boolean = true) {
            val now = nanoTime()
            if (!force && now - lastPublished < 150_000_000L) return
            if (publishedOutcomes.size != outcomes.size) {
                for (i in publishedOutcomes.size until outcomes.size) totals = when (outcomes[i].status) {
                    OutcomeStatus.SAVED -> totals.copy(saved=totals.saved+1)
                    OutcomeStatus.SKIPPED -> totals.copy(skipped=totals.skipped+1)
                    OutcomeStatus.FAILED -> totals.copy(failed=totals.failed+1)
                }
                publishedOutcomes = outcomes.toList()
                state = state.copy(outcomes=publishedOutcomes, totals=totals)
            }
            lastPublished = now
            onProgress(state.copy(outcomes = publishedOutcomes, stopRequested = shouldStop()))
        }
        emit()
        for (photo in unique) {
            if (shouldStop() || !source.attached) break
            state = state.copy(
                finishedFiles = outcomes.size, currentName = photo.name,
                currentBytes = 0, currentSize = photo.size, bytesPerSecond = 0.0,
            )
            emit()
            var destination: OriginalDestination? = null
            try {
                check(photo.sessionId == source.sessionId) { "相机已重新连接，请刷新照片列表后重试" }
                check(photo.size > 0 || photo.size == UNKNOWN_FILE_SIZE) { "相机提供的文件大小无效" }
                val existing = store.existing(photo)
                if (existing != null) {
                    outcomes += TransferOutcome(photo, OutcomeStatus.SKIPPED, existing)
                } else {
                    destination = store.begin(photo)
                    if (!source.canResume(photo)) destination.reset()
                    val resumeStart = destination.resumeOffset
                    val started = nanoTime()
                    var previousBytes = resumeStart
                    source.copyOriginal(photo, destination) { bytes ->
                        // Some providers preallocate their file. The progress is indicative;
                        // completion is exclusively determined by the transport result + size.
                        val count = if (photo.size > 0) bytes.coerceIn(previousBytes, photo.size) else bytes.coerceAtLeast(previousBytes)
                        previousBytes = count
                        val elapsed = ((nanoTime() - started) / 1e9).coerceAtLeast(0.001)
                        state = state.copy(currentBytes = count, bytesPerSecond = (count - resumeStart) / elapsed)
                        emit(false)
                    }
                    val actual = destination.size()
                    check(if (photo.size > 0) actual == photo.size else actual > 0) { "文件大小校验失败：预期 ${photo.size} 字节，实际 $actual 字节" }
                    val uri = destination.commit()
                    destination.close()
                    destination = null
                    outcomes += TransferOutcome(photo, OutcomeStatus.SAVED, uri, sizeVerified = photo.size > 0, actualBytes = actual)
                    state = state.copy(copiedBytes = state.copiedBytes + actual)
                }
            } catch (cancelled: CancellationException) {
                withContext(NonCancellable) {
                    try { destination?.preservePartial() } finally { destination?.close() }
                }
                throw cancelled
            } catch (error: Exception) {
                val cleanupError = runCatching { destination?.preservePartial() }.exceptionOrNull()
                runCatching { destination?.close() }
                val message = error.message ?: error.javaClass.simpleName
                outcomes += TransferOutcome(photo, OutcomeStatus.FAILED,
                    error = message + if (cleanupError != null) "；未完成副本将在下次启动时清理" else "")
            }
            state = state.copy(finishedFiles = outcomes.size)
            emit()
        }
        state = state.copy(
            running = false, finishedFiles = outcomes.size, outcomes = outcomes.toList(),
            stopped = outcomes.size < unique.size,
            stopRequested = shouldStop(),
            elapsedMillis = (nanoTime() - batchStarted) / 1_000_000,
        )
        onProgress(state)
        return state
    }
}
