package com.liuzh.z8transfer.ftp

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidFtpDestinationTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun chosenFolderReceivesOriginalBytesAndFailedWriteRemovesPartial() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val directory = temporary.newFolder("external-folder")
        val tree = DocumentsContract.buildTreeDocumentUri(LOCAL_STORAGE_PROVIDER, "1234-5678:shoot")
        val provider = LocalDiskProvider(tree, directory)
        provider.attachInfo(context, ProviderInfo().apply {
            authority = LOCAL_STORAGE_PROVIDER
            exported = true
            grantUriPermissions = true
        })
        ShadowContentResolver.registerProviderInternal(LOCAL_STORAGE_PROVIDER, provider)
        context.contentResolver.takePersistableUriPermission(tree,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        val destination = AndroidFtpDestination(context, tree)
        destination.prepare()

        val photo = ByteArray(128_000) { it.toByte() }
        val result = destination.receive("DSC_0023.NEF", photo.inputStream(), photo.size.toLong(), {}, {})
        assertEquals("DSC_0023.NEF", result.name)
        assertArrayEquals(photo, File(directory, result.name).readBytes())
        assertEquals(listOf(result.name), directory.list().orEmpty().toList())

        try {
            destination.receive("DSC_0024.NEF", photo.inputStream(), photo.size + 2L, {}, {})
            fail("An incomplete upload must not succeed")
        } catch (_: IOException) {
            assertFalse(File(directory, "DSC_0024.NEF").exists())
            assertEquals(listOf(result.name), directory.list().orEmpty().toList())
        }
    }

    @Test fun phoneRecoveryRemovesOnlyJournaledPendingFiles() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val downloads = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val completed = Uri.withAppendedPath(downloads, "1")
        val interrupted = Uri.withAppendedPath(downloads, "2")
        val journal = context.getSharedPreferences("ftp-partial-files", Context.MODE_PRIVATE)
        journal.edit().putStringSet(PHONE_FTP_PATH, setOf(completed.toString(), interrupted.toString())).apply()
        val deleted = mutableListOf<Uri>()
        val provider = object : ContentProvider() {
            override fun onCreate() = true
            override fun getType(uri: Uri) = "application/octet-stream"
            override fun insert(uri: Uri, values: ContentValues?): Uri? = null
            override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
            override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
                deleted.add(uri)
                return 1
            }
            override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                selectionArgs: Array<out String>?, sortOrder: String?): Cursor =
                MatrixCursor(checkNotNull(projection)).apply {
                    check(uri == completed || uri == interrupted)
                    addRow(listOf(if (uri == interrupted) 1 else 0))
                }
        }
        ShadowContentResolver.registerProviderInternal(checkNotNull(downloads.authority), provider)

        AndroidFtpDestination(context, null).prepare()

        assertEquals(listOf(interrupted), deleted)
        assertTrue(journal.getStringSet(PHONE_FTP_PATH, emptySet()).orEmpty().isEmpty())
    }

    private class LocalDiskProvider(private val tree: Uri, private val directory: File) : ContentProvider() {
        private val rootId = DocumentsContract.getTreeDocumentId(tree)
        override fun onCreate() = true
        override fun getType(uri: Uri) = "application/octet-stream"
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
            selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
            val columns = checkNotNull(projection)
            val cursor = MatrixCursor(columns)
            val id = DocumentsContract.getDocumentId(uri)
            val file = resolve(uri)
            if (file.exists()) cursor.addRow(columns.map { column ->
                when (column) {
                    DocumentsContract.Document.COLUMN_FLAGS -> if (id == rootId) DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE else 0
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME -> file.name
                    else -> null
                }
            })
            return cursor
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
            ParcelFileDescriptor.open(resolve(uri).takeIf { it.isFile } ?: throw FileNotFoundException(uri.toString()),
                ParcelFileDescriptor.parseMode(mode))

        @Suppress("DEPRECATION")
        override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
            val args = checkNotNull(extras)
            val uri = checkNotNull(args.getParcelable<Uri>("uri"))
            val name = args.getString(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            return when (method) {
                "android:createDocument" -> {
                    val created = File(resolve(uri), checkNotNull(name))
                    assertTrue(created.createNewFile())
                    result(created)
                }
                "android:renameDocument" -> {
                    val current = resolve(uri)
                    val renamed = File(directory, checkNotNull(name))
                    assertTrue(current.renameTo(renamed))
                    result(renamed)
                }
                "android:deleteDocument" -> { assertTrue(resolve(uri).delete()); Bundle() }
                else -> super.call(method, arg, extras)
            }
        }

        private fun resolve(uri: Uri): File {
            val id = DocumentsContract.getDocumentId(uri)
            return if (id == rootId) directory else File(directory, id.removePrefix("$rootId/"))
        }

        private fun result(file: File) = Bundle().apply {
            putParcelable("uri", DocumentsContract.buildDocumentUriUsingTree(tree, "$rootId/${file.name}"))
        }
    }
}
