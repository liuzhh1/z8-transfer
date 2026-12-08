package com.liuzh.z8transfer.core

import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.FileDescriptor
import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneId

class ReliableTransferTest {
    private fun photo() = CameraPhoto("s", "camera", 1, "card", "CF", 10, "DCIM", "A.NEF", 100, 1000, 2000, PhotoKind.RAW,
        identityTakenAt="20261208T120000", identityModifiedAt="20261208T130000")
    @Test fun rawPtpIdentitySurvivesTimezoneAndHandleChangesButNotSourceChanges() {
        val original = photo()
        assertEquals(original.importKey, original.copy(sessionId="new",handle=99,takenAt=5000,modifiedAt=6000).importKey)
        for (changed in listOf(original.copy(identityTakenAt="20261208T120001"), original.copy(storageIdentity="new"),
            original.copy(size=101), original.copy(folder="OTHER"), original.copy(cameraIdentity="other")))
            assertNotEquals(original.importKey, changed.importKey)
    }
    @Test fun legacyKeysIncludeOriginalTimezoneAndExcludeNewIdentity() {
        val p=photo()
        val zone=ZoneId.of("Pacific/Honolulu")
        val old=p.copy(takenAt=LocalDateTime.of(2026,12,8,12,0).atZone(zone).toInstant().toEpochMilli(),
            modifiedAt=LocalDateTime.of(2026,12,8,13,0).atZone(zone).toInstant().toEpochMilli(), identityTakenAt=null,identityModifiedAt=null)
        assertTrue(p.legacyImportKeys().contains(old.importKey))
        assertFalse(p.legacyImportKeys().contains(p.importKey))
    }
    @Test fun sortedBatchMergeMatchesGlobalSortIncludingTiesAndKeepsInputImmutable() {
        val all=(0..999).map { photo().copy(name="$it.NEF", handle=it+1, takenAt=(it%17).toLong()) }.shuffled(java.util.Random(3))
        var merged=emptyList<CameraPhoto>()
        all.chunked(32).forEach { batch ->
            val old=merged.toList(); val reference=merged
            merged=mergePhotoBatch(merged,batch)
            assertEquals(old,reference)
        }
        assertEquals(all.sortedWith(PHOTO_ORDER),merged)
        assertSame(merged,mergePhotoBatch(merged,emptyList()))
    }
    @Test fun onlyDeclaredOffsetOperationsEnableResumeAndOffsetsRemain64Bit() {
        assertNull(partialOperation(setOf(0x9400),100)) // HiSpeed is sequential, not random access.
        assertNull(partialOperation(setOf(0x101b),6L*1024*1024*1024))
        assertEquals(0x101b,partialOperation(setOf(0x101b),100))
        assertEquals(0x9431,partialOperation(setOf(0x9431),6L*1024*1024*1024))
        assertArrayEquals(intArrayOf(4,17,2,100,0),partialParameters(0x9431,4,(2L shl 32)+17,100))
        assertThrows(IllegalArgumentException::class.java) { partialParameters(0x101b,4,1L shl 32,10) }
    }
    @Test fun incrementalUiOrderingHandlesNewFilesRemovalAndSortSwitch() {
        val index=PhotoOrderIndex()
        val a=photo().copy(name="Z.NEF",handle=1,takenAt=2)
        val b=photo().copy(name="a.NEF",handle=2,takenAt=1)
        val c=photo().copy(name="C.NEF",handle=3,takenAt=3)
        assertEquals(PhotoSort.NAME_ASC.apply(listOf(a,b)),index.update(listOf(a,b),PhotoSort.NAME_ASC))
        assertEquals(PhotoSort.NAME_ASC.apply(listOf(a,b,c)),index.update(listOf(a,b,c),PhotoSort.NAME_ASC))
        assertEquals(listOf(c,a),index.update(listOf(c,a),PhotoSort.NEWEST))
        assertEquals(listOf(a),index.update(listOf(a),PhotoSort.NEWEST))
    }

    private class CheckpointTarget(var offset: Long = 0) : OriginalDestination {
        val bytes=ByteArrayOutputStream()
        val checkpoints=mutableListOf<Long>()
        override val fileDescriptor get()=FileDescriptor()
        override val supportsResume=true
        override val resumeOffset get()=offset
        override fun size()=offset+bytes.size()
        override fun checkpoint(bytes: Long) { checkpoints+=bytes }
        override suspend fun commit()="uri"
        override suspend fun rollback()=Unit
        override fun close()=Unit
    }
    @Test fun partialCopyStartsAtCheckpointAndPublishesOnlyCompletedChunks() = runTest {
        val total=PARTIAL_CHUNK+19L
        val target=CheckpointTarget(PARTIAL_CHUNK.toLong())
        val offsets=mutableListOf<Long>();val progress=mutableListOf<Long>()
        copyPartial(photo().copy(size=total),target,target.bytes,progress::add) { offset,count,sink ->
            offsets+=offset; assertEquals(19,count); sink(ByteArray(count){7},0,count)
        }
        assertEquals(listOf(PARTIAL_CHUNK.toLong()),offsets)
        assertEquals(listOf(total),target.checkpoints)
        assertEquals(listOf(PARTIAL_CHUNK.toLong(),total),progress)
    }
    @Test fun failedOrShortChunkNeverAdvancesDurableOffset() = runTest {
        for (throwReply in listOf(false,true)) {
            val target=CheckpointTarget()
            try {
                copyPartial(photo(),target,target.bytes,{}) { _,_,sink ->
                    sink(byteArrayOf(1,2),0,2)
                    if (throwReply) throw IOException("reply lost")
                }
                fail("short chunk must fail")
            } catch (_: Exception) { assertTrue(target.checkpoints.isEmpty()) }
        }
    }
}
