package com.liuzh.z8transfer.core

import java.io.IOException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Read-only object catalogue. Callers execute it under their own transport lock. */
internal class PtpMediaCatalog(
    private val sessionId: String,
    private val identity: String,
    private val operations: Set<Int>,
    private val strictHandles: Boolean,
    private val checkLive: () -> Unit,
    private val command: (Int, IntArray) -> PtpReply,
) {
    data class Card(val label: String, val identity: String)

    fun card(id: Int): Card {
        return readCard(command(0x1005, intArrayOf(id)).requireOk())
    }

    private fun readCard(reply: PtpReply): Card {
        val p = PtpData(reply.data)
        p.u16(); p.u16(); p.u16()
        val capacity = p.u64()
        p.u64(); p.u32()
        val label = p.string().ifBlank { "存储卡" }
        val volume = p.string().ifBlank { "session:$sessionId" }
        return Card(label, "$volume:$capacity")
    }

    suspend fun scan(filter: PhotoScanFilter, onBatch: (List<CameraPhoto>) -> Unit, onExamined: (Int) -> Unit) {
        checkLive()
        val stores = PtpData(command(0x1004, intArrayOf()).requireOk().data).array32()
        var examined = 0
        val batch = mutableListOf<CameraPhoto>()
        var readable = 0
        var skipped = 0
        storesLoop@ for (storage in stores.distinct()) {
            if (!filter.acceptsStorage(storage)) continue
            val infoReply = command(0x1005, intArrayOf(storage))
            if (infoReply.code == 0x2013 || infoReply.code == 0x2008) { skipped++; continue }
            val card = readCard(infoReply.requireOk())
            val directories = ArrayDeque<Pair<Int, String>>()
            val seen = mutableSetOf<Int>()
            directories.add(-1 to "")
            while (directories.isNotEmpty()) {
                currentCoroutineContext().ensureActive(); checkLive()
                val (parent, folder) = directories.removeFirst()
                val listing = command(0x1007, intArrayOf(storage, 0, parent))
                // Ignore a missing store at the root only. Mid-scan removal, transport errors,
                // a malformed reply and object failures are never reported as a successful scan.
                if (parent == -1 && (listing.code == 0x2013 || listing.code == 0x2008)) {
                    skipped++; continue@storesLoop
                }
                val handles = PtpData(listing.requireOk().data).array32()
                for (handle in filter.handles(handles)) {
                    currentCoroutineContext().ensureActive(); checkLive()
                    if (!seen.add(handle) || strictHandles && (handle == 0 || handle == -1)) continue
                    val info = objectInfo(handle)
                    if (strictHandles) check(info.storage == storage) { "相机返回了其他存储卡的文件，请重连" }
                    examined++
                    if (info.isDirectory) directories.add(handle to listOf(folder, info.name).filter(String::isNotEmpty).joinToString("/"))
                    else if (filter.matches(info.name, info.created, info.modified)) batch += CameraPhoto(sessionId, identity, storage, card.identity, card.label, handle,
                        folder, info.name, objectSize(handle, info.rawSize), info.created, info.modified,
                        PhotoKind.fromName(info.name)!!, info.thumbnail, info.rawSize, info.parent, info.rawCreated, info.rawModified)
                    if (examined % 32 == 0) {
                        if (batch.isNotEmpty()) { onBatch(batch.toList()); batch.clear() }
                        onExamined(examined)
                    }
                }
            }
            readable++
        }
        if (readable == 0 && (skipped > 0 || filter.storageId != null)) throw IOException("所选存储卡不可用，请检查卡槽，或切换到全部存储卡后刷新")
        if (batch.isNotEmpty()) onBatch(batch.toList())
        onExamined(examined)
    }

    fun objectInfo(handle: Int): PtpObject = PtpObject.parse(command(0x1008, intArrayOf(handle)).requireOk().data)
    fun objectSize(handle: Int, reported: Long): Long {
        if (reported != 0xffffffffL) return reported
        if (0x9803 in operations) {
            val result = command(0x9803, intArrayOf(handle, 0xdc04))
            if (result.code == 0x2001 && result.data.size == 8) return PtpData(result.data).u64()
        }
        if (0x9805 in operations) {
            val result = command(0x9805, intArrayOf(handle, 0, 0xdc04, 0, 0))
            if (result.code == 0x2001 && result.data.size >= 20) {
                val p = PtpData(result.data)
                if (p.u32() == 1L && p.i32() == handle && p.u16() == 0xdc04 && p.u16() == 0x0008) return p.u64()
            }
        }
        return UNKNOWN_FILE_SIZE
    }
}
