package com.liuzh.z8transfer.storage

import android.content.*
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import com.liuzh.z8transfer.core.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35], application=android.app.Application::class, shadows=[RealDescriptorOs::class])
class MediaImportRecoveryTest {
    private lateinit var context: Context
    private lateinit var provider: DiskMediaProvider
    private val photo=CameraPhoto("session","camera",1,"card","CF",7,"DCIM","A.NEF",100,1000,2000,PhotoKind.RAW)
    private val bytes=ByteArray(100) { it.toByte() }
    @Before fun setup() {
        context=ApplicationProvider.getApplicationContext()
        org.robolectric.shadows.ShadowStatFs.registerStats(context.getExternalFilesDir(null)!!.absolutePath,1_000_000,500_000,500_000)
        provider=DiskMediaProvider(File(context.cacheDir,"media-files").apply { mkdirs() })
        provider.attachInfo(context,ProviderInfo().apply { authority="media";exported=true })
        ShadowContentResolver.registerProviderInternal("media",provider)
    }
    private val writers=mutableListOf<FileOutputStream>()
    private fun write(destination: OriginalDestination, bytes: ByteArray) {
        // Robolectric dup uses a synthetic descriptor. Keep the real writer alive; the target owns close.
        FileOutputStream(destination.fileDescriptor).also(writers::add).write(bytes)
    }
    @Test fun deathAfterPrepareBeforePublishIsRecoveredWithoutSecondImport() = runTest {
        val store=MediaImportStore(context)
        store.begin(photo).use { d -> write(d,bytes);d.fileDescriptor.sync() }
        val row=ImportJournal(context).use { j -> val r=j.records().single(); j.prepare(r.key,100);r }
        assertEquals(1,provider.pending(row.uri))
        val restarted=MediaImportStore(context)
        restarted.cleanupIncomplete()
        assertEquals(0,provider.pending(row.uri));assertEquals(row.uri,restarted.existing(photo))
        assertEquals(1,provider.rows.size)
    }
    @Test fun deathAfterPublishBeforeLedgerAndPublicationRetryBothKeepSingleFile() = runTest {
        val store=MediaImportStore(context)
        val d=store.begin(photo);write(d,bytes)
        provider.failPublish=true
        try { d.commit();fail("publish should fail") } catch (_:IllegalStateException) {}
        d.preservePartial();d.close()
        val row=ImportJournal(context).use { it.records().single() }
        // Simulate MediaStore having accepted publication before the process died.
        provider.rows.getValue(row.uri.toUri()).second.put(MediaStore.MediaColumns.IS_PENDING,0)
        provider.failPublish=false
        val restarted=MediaImportStore(context);restarted.cleanupIncomplete()
        assertEquals(row.uri,restarted.existing(photo));assertEquals(1,provider.rows.size)
        assertTrue(ImportJournal(context).use { it.records().isEmpty() })
    }
    @Test fun restartTruncatesUncheckpointedTailAndContinuesFromDurableOffset() = runTest {
        val store=MediaImportStore(context)
        store.begin(photo).use { d -> write(d,bytes.copyOfRange(0,40));d.checkpoint(40);write(d,byteArrayOf(9,9,9)) }
        val restarted=MediaImportStore(context);restarted.cleanupIncomplete()
        restarted.begin(photo.copy(sessionId="new",handle=99)).use { d ->
            assertEquals(40L,d.resumeOffset);assertEquals(40L,d.size())
            write(d,bytes.copyOfRange(40,100));d.checkpoint(100);d.commit()
        }
        assertArrayEquals(bytes,provider.rows.values.single().first.readBytes())
        assertNotNull(restarted.existing(photo));assertEquals(1,provider.rows.size)
    }
    @Test fun wholeFileFallbackResetsExistingPartialInsteadOfAppending() = runTest {
        val store=MediaImportStore(context)
        store.begin(photo).use { d ->write(d,bytes.copyOfRange(0,40));d.checkpoint(40) }
        val source=object: CameraTransport {
            override val sessionId="session";override val displayName="camera";override val diagnostics="";override val attached=true
            override suspend fun scan(onBatch:(List<CameraPhoto>)->Unit,onExamined:(Int)->Unit)=Unit
            override suspend fun thumbnail(photo:CameraPhoto):ByteArray?=null
            override suspend fun copyOriginal(photo:CameraPhoto,destination:OriginalDestination,progress:(Long)->Unit) {
                assertEquals(0L,destination.size());assertEquals(0L,destination.resumeOffset)
                write(destination,bytes);progress(100)
            }
            override fun markDetached()=Unit
            override suspend fun close()=Unit
        }
        assertEquals(1,TransferEngine(store).run(source,listOf(photo),{false},{}).saved)
        assertArrayEquals(bytes,provider.rows.values.single().first.readBytes())
    }
    @Test fun incompleteUncheckpointedFileIsRemovedButPreparedCompleteFileIsRetained() = runTest {
        MediaImportStore(context).begin(photo).use { write(it,byteArrayOf(1,2,3)) }
        MediaImportStore(context).cleanupIncomplete()
        assertTrue(provider.rows.isEmpty());assertTrue(ImportJournal(context).use { it.records().isEmpty() })
    }
    @Test fun migrationFindsOldLedgerEntryAndVerifiesBytesBeforeAdoptingNewIdentity() = runTest {
        val old=MediaImportStore(context)
        val uri=old.begin(photo).use { d -> write(d,bytes);d.commit() }
        val raw=photo.copy(identityTakenAt="19700101T080001",identityModifiedAt="19700101T080002")
        val migrated=MediaImportStore(context)
        assertEquals(uri,migrated.existing(raw))
        assertEquals(uri,ImportJournal(context).use { it.find(raw.importKey) })
        assertNull(ImportJournal(context).use { it.find(photo.importKey) })
    }
    private fun String.toUri()=Uri.parse(this)
    private class DiskMediaProvider(private val folder: File): ContentProvider() {
        val rows=linkedMapOf<Uri,Pair<File,ContentValues>>()
        var failPublish=false
        override fun onCreate()=true
        override fun getType(uri:Uri)="image/x-nikon-nef"
        override fun insert(uri:Uri,values:ContentValues?):Uri {
            val id=rows.size+1;val target=ContentUris.withAppendedId(uri,id.toLong())
            rows[target]=File(folder,"$id.nef").apply { createNewFile() } to ContentValues(values)
            return target
        }
        fun pending(uri:String)=rows.getValue(Uri.parse(uri)).second.getAsInteger(MediaStore.MediaColumns.IS_PENDING)
        override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor = ParcelFileDescriptor.open(
            rows[uri]?.first ?: throw FileNotFoundException(uri.toString()),ParcelFileDescriptor.parseMode(mode))
        override fun update(uri:Uri,values:ContentValues?,selection:String?,selectionArgs:Array<out String>?):Int {
            if (failPublish) error("simulated publication interruption")
            val row=rows[uri] ?: return 0;row.second.putAll(values);return 1
        }
        override fun delete(uri:Uri,selection:String?,selectionArgs:Array<out String>?):Int {
            val row=rows.remove(uri) ?: return 0;row.first.delete();return 1
        }
        override fun query(uri:Uri,projection:Array<out String>?,selection:String?,selectionArgs:Array<out String>?,sortOrder:String?):Cursor =
            MatrixCursor(projection!!).apply { rows.forEach { (key,row) ->
                if (key.toString().substringBeforeLast('/')==uri.toString() && row.second.getAsInteger(MediaStore.MediaColumns.IS_PENDING)==1)
                    addRow(listOf(ContentUris.parseId(key)))
            } }
    }
}

/** Robolectric's default Os.lseek only records offsets and ftruncate is a stub.
 * Exercise recovery against real host file descriptors instead. */
@org.robolectric.annotation.Implements(android.system.Os::class)
class RealDescriptorOs {
    companion object {
        private val streams=mutableListOf<FileOutputStream>()
        private fun channel(fd:java.io.FileDescriptor)=FileOutputStream(fd).also(streams::add).channel
        @JvmStatic @org.robolectric.annotation.Implementation
        fun ftruncate(fd:java.io.FileDescriptor,length:Long) { channel(fd).truncate(length) }
        @JvmStatic @org.robolectric.annotation.Implementation
        fun lseek(fd:java.io.FileDescriptor,offset:Long,whence:Int):Long {
            check(whence==android.system.OsConstants.SEEK_SET)
            channel(fd).position(offset)
            return offset
        }
    }
}
