package com.liuzh.z8transfer.storage

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.provider.MediaStore
import android.system.Os
import android.system.OsConstants
import androidx.core.net.toUri
import com.liuzh.z8transfer.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileDescriptor
import java.io.IOException

class MediaImportStore(context: Context) : ImportStore {
    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver
    private val ledger = ImportJournal(appContext)
    private val collections: List<Uri> = listOf(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY))
    private fun collection(photo: CameraPhoto): Uri = when {
        photo.kind.isPhoto -> collections[0]
        photo.kind == PhotoKind.NEV || photo.kind == PhotoKind.OTHER -> collections[2]
        else -> collections[1]
    }
    private fun actual(uri: Uri): Long? = runCatching { resolver.openFileDescriptor(uri, "r")?.use { it.statSize } }.getOrNull()
    private fun publish(uri: Uri) {
        check(resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) == 1) { "无法完成相册文件发布" }
    }

    /** Complete prepared publications first; keep only verified, durable partial checkpoints. */
    suspend fun cleanupIncomplete() = withContext(Dispatchers.IO) {
        val retained = mutableSetOf<Uri>()
        for (record in ledger.records()) {
            val uri = record.uri.toUri()
            val size = actual(uri)
            if (record.state == "PREPARED" && record.actual > 0 && size == record.actual &&
                (record.expected <= 0 || size == record.expected)) {
                publish(uri)
                ledger.finish(record.key, record.uri)
            } else if (record.state == "COPYING" && record.expected > 0 && record.checkpoint in 1..record.expected &&
                size != null && size >= record.checkpoint) {
                resolver.openFileDescriptor(uri, "rw")!!.use { Os.ftruncate(it.fileDescriptor, record.checkpoint); it.fileDescriptor.sync() }
                retained += uri
            } else {
                resolver.delete(uri, null, null); ledger.discard(record.key)
            }
        }
        val selection = "${MediaStore.MediaColumns.IS_PENDING} = 1 AND ${MediaStore.MediaColumns.OWNER_PACKAGE_NAME} = ? AND " +
            "(${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? OR ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? OR ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?)"
        val stale = mutableListOf<Uri>()
        for (collection in collections) resolver.query(collection, arrayOf(MediaStore.MediaColumns._ID), selection,
            arrayOf(appContext.packageName, "Pictures/Z8Transfer/%", "Movies/Z8Transfer/%", "Download/Z8Transfer/%"), null)?.use { cursor ->
            while (cursor.moveToNext()) stale += ContentUris.withAppendedId(collection, cursor.getLong(0))
        }
        for (uri in stale) if (uri !in retained) resolver.delete(uri, null, null)
    }

    override suspend fun existing(photo: CameraPhoto): String? = withContext(Dispatchers.IO) {
        if (!photo.hasReliableIdentity) return@withContext null
        // Recover a publication failure in the same process as well as after restart.
        ledger.record(photo.importKey)?.takeIf { it.state == "PREPARED" }?.let {
            if (actual(it.uri.toUri()) == it.actual && it.actual > 0 && (it.expected <= 0 || it.actual == it.expected)) {
                publish(it.uri.toUri()); ledger.finish(it.key, it.uri)
            }
        }
        val candidates = sequenceOf(photo.importKey) + if (ledger.legacyCandidates.isEmpty()) emptySequence() else photo.legacyImportKeys().filter { it in ledger.legacyCandidates }
        for (key in candidates) {
            val uri = ledger.find(key) ?: continue
            if (actual(uri.toUri()) == photo.size) {
                if (key != photo.importKey) { ledger.put(photo.importKey, uri); ledger.remove(key) }
                return@withContext uri
            }
            ledger.remove(key)
        }
        null
    }

    override suspend fun begin(photo: CameraPhoto): OriginalDestination = withContext(Dispatchers.IO) {
        val old = ledger.record(photo.importKey)
        val checkpoint = old?.takeIf { it.state == "COPYING" && it.expected == photo.size && photo.hasReliableIdentity &&
            it.checkpoint in 1..photo.size && (actual(it.uri.toUri()) ?: -1) >= it.checkpoint }
        val available = StatFs(appContext.getExternalFilesDir(null)?.absolutePath ?: appContext.filesDir.absolutePath).availableBytes
        val needed = (photo.size.coerceAtLeast(0) - (checkpoint?.checkpoint ?: 0)).coerceAtLeast(0)
        check(needed < Long.MAX_VALUE - 32L*1024*1024 && available > needed + 32L*1024*1024) { "手机存储空间不足，请至少额外预留 32 MiB" }
        if (checkpoint != null) {
            val descriptor = resolver.openFileDescriptor(checkpoint.uri.toUri(), "rw") ?: error("无法恢复未完成文件")
            try { return@withContext MediaDestination(checkpoint.uri.toUri(), descriptor, photo, checkpoint.checkpoint).apply { seekCheckpoint() } }
            catch (error: Exception) { descriptor.close(); throw error }
        }
        check(old?.state != "PREPARED") { "相册文件发布待恢复，请重新启动 App 后重试" }
        if (old != null) { resolver.delete(old.uri.toUri(), null, null); ledger.discard(old.key) }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, safeSegment(photo.name))
            put(MediaStore.MediaColumns.MIME_TYPE, if (photo.kind == PhotoKind.HEIF && photo.name.endsWith(".heic", true)) "image/heic" else photo.kind.mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, photo.relativeDirectory())
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            if (photo.sortTime > 0 && photo.kind.isPhoto) put(MediaStore.Images.ImageColumns.DATE_TAKEN, photo.sortTime)
        }
        val uri = resolver.insert(collection(photo), values) ?: throw IOException("无法在手机存储创建文件")
        try {
            ledger.start(photo.importKey, uri.toString(), photo.size)
            val descriptor = resolver.openFileDescriptor(uri, "rw") ?: throw IOException("无法打开手机存储文件")
            MediaDestination(uri, descriptor, photo, 0).apply { seekCheckpoint() }
        } catch (error: Exception) {
            resolver.delete(uri, null, null); ledger.discard(photo.importKey); throw error
        }
    }

    private inner class MediaDestination(private val uri: Uri, private val descriptor: ParcelFileDescriptor,
        private val photo: CameraPhoto, private var durableBytes: Long) : OriginalDestination {
        private var descriptorClosed = false
        private var prepared = false
        override val fileDescriptor: FileDescriptor get() = descriptor.fileDescriptor
        override fun size(): Long = descriptor.statSize
        override val supportsResume: Boolean get() = photo.hasReliableIdentity
        override val resumeOffset: Long get() = durableBytes
        fun seekCheckpoint() {
            Os.ftruncate(fileDescriptor, durableBytes)
            Os.lseek(fileDescriptor, durableBytes, OsConstants.SEEK_SET)
        }
        override fun reset() { durableBytes = 0; seekCheckpoint(); ledger.discard(photo.importKey); ledger.start(photo.importKey, uri.toString(), photo.size) }
        override fun checkpoint(bytes: Long) {
            check(supportsResume && bytes in durableBytes..photo.size && size() == bytes)
            fileDescriptor.sync() // Data must reach disk BEFORE the durable offset advances.
            ledger.checkpoint(photo.importKey, bytes); durableBytes = bytes
        }
        override suspend fun commit(): String {
            fileDescriptor.sync()
            ledger.prepare(photo.importKey, size()); prepared = true
            publish(uri)
            ledger.finish(photo.importKey, uri.toString())
            return uri.toString()
        }
        override suspend fun preservePartial() {
            if (prepared) return // Publication is recoverable even if already visible in the gallery.
            if (durableBytes > 0) { seekCheckpoint(); fileDescriptor.sync() } else rollback()
        }
        override suspend fun rollback() {
            if (prepared) return
            close(); resolver.delete(uri, null, null); ledger.discard(photo.importKey)
        }
        override fun close() { if (!descriptorClosed) { descriptorClosed = true; descriptor.close() } }
    }
}
