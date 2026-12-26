package com.liuzh.z8transfer.localphotos

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.liuzh.z8transfer.core.PhotoKind
import com.liuzh.z8transfer.scoring.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

internal class FakeAlbum : ContentProvider() {
    fun register(context: Context) {
        attachInfo(context, android.content.pm.ProviderInfo().apply { authority = "media"; exported = true; applicationInfo = context.applicationInfo })
        ShadowContentResolver.registerProviderInternal("media", this)
    }
    var queries = 0
    var mutations = 0
    var sample: java.io.File? = null
    override fun openFile(uri: Uri, mode: String): android.os.ParcelFileDescriptor {
        check(mode == "r"); val file = sample ?: throw java.io.FileNotFoundException()
        return android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
    }
    override fun onCreate() = true
    override fun getType(uri: Uri) = "image/jpeg"
    override fun insert(uri: Uri, values: ContentValues?): Uri? { mutations++; return null }
    override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<out String>?): Int { mutations++; return 0 }
    override fun delete(uri: Uri, where: String?, args: Array<out String>?): Int { mutations++; return 0 }
    override fun query(uri: Uri, projection: Array<out String>?, where: String?, args: Array<out String>?, order: String?): Cursor {
        queries++
        return MatrixCursor(projection!!).apply {
            addRow(arrayOf<Any>(22L,"same.JPG","image/jpeg",303,15000,15,"external_primary",2))
            addRow(arrayOf<Any>(21L,"same.NEF","image/x-nikon-nef",505,15000,15,"external_primary",1))
        }
    }
}
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LocalPhotosTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    @Test fun photoPermissionIsReadOnlyAndSdkSpecific() {
        assertArrayEquals(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), albumPermissions(29))
        assertArrayEquals(arrayOf(Manifest.permission.READ_MEDIA_IMAGES), albumPermissions(33))
        assertArrayEquals(arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED), albumPermissions(35))
    }
    @Test fun partialAccessAndRevocationStopIndexReads() = runBlocking {
        val fake = FakeAlbum().also { it.register(ctx) }
        shadowOf(ctx).grantPermissions(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        assertEquals(AlbumAccess.SELECTED, albumAccess(ctx))
        val page = listLocal(ctx, 1)
        assertEquals("same.JPG", page.photos.single().name); assertTrue(page.more)
        shadowOf(ctx).denyPermissions(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        assertEquals(AlbumAccess.NONE, albumAccess(ctx))
        try { listLocal(ctx, 4); fail() } catch (_: SecurityException) {}
        assertEquals(1, fake.queries); assertEquals(0, fake.mutations)
    }
    @Test fun rawJpegAreIndependentAndModifiedContentCannotReuseOldScore() {
        val uri = Uri.parse("content://media/external_primary/images/media/2")
        val jpeg = localEntry(uri, 2, "A.JPG", "image/jpeg", 999,5,6,8)
        val raw = localEntry(Uri.parse("content://media/external_primary/images/media/3"), 3,"A.NEF","image/x-nikon-nef",999,5,6,8)
        assertEquals(PhotoKind.RAW, raw.kind)
        val edit = localEntry(uri, 2, "A.JPG","image/jpeg",999,5,6,9)
        assertNotEquals(jpeg.importKey, edit.importKey)
        val targets = photoScorePlan(listOf(raw,jpeg), listOf(raw,jpeg))
        assertEquals(2, targets.size); assertTrue(targets.all { it.aliases.size == 1 })
    }
    @Test fun localCacheCannotPruneOrReplaceCameraCache() {
        val v = PhotoScore(8f,1f,0f,0f,10f,ScoreSource.PREVIEW,720,480,1f,1f,100)
        PhotoScoreStore(ctx,"camera-model").use { it.write(mapOf("key" to v)) }
        PhotoScoreStore(ctx,"local-model","local-photo-scores.db").use {
            assertTrue(it.read(listOf("key")).isEmpty()); it.write(mapOf("key" to v.copy(aesthetic=3f))); it.prune()
        }
        PhotoScoreStore(ctx,"camera-model").use { assertEquals(v,it.read(listOf("key"))["key"]) }
    }
    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun realJpegBytesFromIndexedMediaReachTheSizedDecoder() = runBlocking {
        shadowOf(ctx).grantPermissions(Manifest.permission.READ_MEDIA_IMAGES)
        val image = android.graphics.Bitmap.createBitmap(1200, 800, android.graphics.Bitmap.Config.ARGB_8888)
        image.eraseColor(android.graphics.Color.BLUE)
        val file = java.io.File(ctx.cacheDir, "fixture.jpg")
        file.outputStream().use { assertTrue(image.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it)) }
        image.recycle()
        val provider = FakeAlbum().also { it.sample = file; it.register(ctx) }
        val photo = listLocal(ctx,1).photos.single()

        // The Windows Robolectric native library rejects ImageDecoder.nCreate(fd)
        // with "Only supported on Android". Validate provider bytes, Android's real
        // image codec and production scaling separately; device FD transport remains a physical-phone check.
        val uri = Uri.parse(photo.storageIdentity)
        val bytes = requireNotNull(ctx.contentResolver.openAssetFileDescriptor(uri, "r")).use { descriptor ->
            descriptor.createInputStream().use { it.readBytes() }
        }
        assertArrayEquals(file.readBytes(), bytes)
        fun decode(edge: Int): android.graphics.Bitmap = android.graphics.ImageDecoder.decodeBitmap(
            android.graphics.ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))) { decoder, info, _ ->
            val (w,h) = targetDimensions(info.size.width, info.size.height, edge)
            decoder.setTargetSize(w,h); decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val preview = decode(1600); assertEquals(1200,preview.width); assertEquals(800,preview.height)
        val input = decode(720); assertEquals(720,input.width); assertEquals(480,input.height)
        assertTrue(android.graphics.Color.blue(input.getPixel(300,240)) > 225)
        assertEquals(0,provider.mutations)
    }

    @Test fun decodeBudgetHandlesLargePanoramasAndDoesNotUpscale() {
        assertEquals(720 to 1, targetDimensions(50000,1,720))
        assertEquals(480 to 720, targetDimensions(4000,6000,720))
        assertEquals(100 to 200, targetDimensions(100,200,720))
    }
}
