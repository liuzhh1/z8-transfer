package com.liuzh.z8transfer.storage

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.liuzh.z8transfer.core.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35], application=android.app.Application::class)
class DurableStorageTest {
    private val context: Context get()=ApplicationProvider.getApplicationContext()
    private fun photo(handle: Int=1) = CameraPhoto("old", "camera", 1,"card","CF",handle,"DCIM","A$handle.NEF",100,1000,2000,PhotoKind.RAW)
    @Test fun persistedQueueRebindsFreshHandlesAndKeepsFailuresAndUnmatchedTasks() {
        val original=photo();val next=photo(2)
        DownloadQueue(context).use { q -> q.enqueue(listOf(original,next,original)); assertEquals(2,q.count()) }
        DownloadQueue(context).use { q ->
            val current=original.copy(sessionId="fresh",handle=99)
            assertEquals(listOf(current),q.match(listOf(current,next.copy(storageIdentity="other"))))
            q.complete(listOf(TransferOutcome(current,OutcomeStatus.FAILED)))
            assertEquals(2,q.count())
            q.complete(listOf(TransferOutcome(current,OutcomeStatus.SKIPPED,"uri")))
            assertEquals(1,q.count())
        }
        DownloadQueue(context).use { assertEquals(1,it.count());assertTrue(it.match(listOf(photo(2).copy(size=101))).isEmpty()) }
    }
    @Test fun ledgerSurvivesReopenAndFinishesPublicationAtomically() {
        ImportJournal(context).use { j ->
            j.start("source","content://media/1",100)
            j.checkpoint("source",40)
            assertThrows(IllegalStateException::class.java) { j.checkpoint("source",39) }
            assertThrows(IllegalStateException::class.java) { j.prepare("source",99) }
            j.prepare("source",100)
            assertNull(j.find("source"))
        }
        ImportJournal(context).use { j ->
            val record=j.records().single()
            assertEquals("PREPARED",record.state);assertEquals(100L,record.actual);assertEquals(40L,record.checkpoint)
            j.finish(record.key,record.uri)
        }
        ImportJournal(context).use { j -> assertEquals("content://media/1",j.find("source"));assertTrue(j.records().isEmpty()) }
    }
    @Test fun legacyDatabaseUpgradePreservesExistingImports() {
        context.openOrCreateDatabase("imports.db",Context.MODE_PRIVATE,null).use { db ->
            db.execSQL("CREATE TABLE imports (source_key TEXT PRIMARY KEY, uri TEXT NOT NULL, saved_at INTEGER NOT NULL)")
            db.execSQL("INSERT INTO imports VALUES ('old','content://media/42',1)")
            db.version=1
        }
        ImportJournal(context).use { j ->
            assertEquals("content://media/42",j.find("old"));assertTrue(j.records().isEmpty())
            j.start("new","content://media/43",100)
        }
        ImportJournal(context).use { assertEquals(1,it.records().size);assertNotNull(it.find("old")) }
    }

    @Test fun existingPlusIncomingNeverExceedsPreviewBudgetAndOldTargetDoesNotCountTwice() {
        val folder=File(context.cacheDir,"budget").apply { mkdirs() }
        fun file(name: String,size: Long,time: Long) = File(folder,name).apply { RandomAccessFile(this,"rw").use { it.setLength(size) };setLastModified(time) }
        val first=file("first",400,1000);val second=file("second",100,2000);val target=file("incoming",200,3000)
        reservePreviewBudget(folder,target,400,512)
        assertFalse(first.exists());assertTrue(second.exists());assertFalse(target.exists())
        file("incoming",400,3000)
        assertTrue(folder.listFiles()!!.sumOf { it.length() }<=512)
        assertThrows(IllegalArgumentException::class.java) { reservePreviewBudget(folder,target,513,512) }
        assertTrue(target.exists())
    }
}
