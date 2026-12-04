package com.liuzh.z8transfer.ftp

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.net.toUri
import com.liuzh.z8transfer.core.PhotoKind
import java.io.IOException
import java.io.InputStream
import java.util.UUID

internal const val PHONE_FTP_PATH = "Download/Z8Transfer FTP"
internal const val LOCAL_STORAGE_PROVIDER = "com.android.externalstorage.documents"

internal class AndroidFtpDestination(context: Context, private val tree: Uri?) : FtpDestination {
    private val resolver = context.contentResolver
    private val downloads = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    private val journal = context.getSharedPreferences("ftp-partial-files", Context.MODE_PRIVATE)
    private val journalKey = tree?.toString() ?: PHONE_FTP_PATH
    private val root = tree?.let { DocumentsContract.buildDocumentUriUsingTree(it, DocumentsContract.getTreeDocumentId(it)) }

    fun prepare() {
        if (root != null) {
            check(tree?.authority == LOCAL_STORAGE_PROVIDER) { "请选择手机、SD 卡或 USB 存储中的文件夹" }
            check(resolver.persistedUriPermissions.any { it.uri == tree && it.isReadPermission && it.isWritePermission }) {
                "目录访问授权已失效，请重新选择保存目录"
            }
            check(availableFolder()) { "保存目录不可写。请检查外接盘是否已挂载，或重新选择目录" }
        }
        recoverPendingUploads()
    }

    private fun availableFolder(): Boolean =
        resolver.query(checkNotNull(root), arrayOf(DocumentsContract.Document.COLUMN_FLAGS), null, null, null)?.use {
            it.moveToFirst() && it.getInt(0) and DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE != 0
        } ?: false

    private fun journalEntries(): Set<String> = journal.getStringSet(journalKey, emptySet()).orEmpty().toSet()

    private fun recordPending(uri: Uri, pending: Boolean): Boolean {
        val entries = journalEntries()
        return journal.edit().putStringSet(journalKey, if (pending) entries + uri.toString() else entries - uri.toString()).commit()
    }

    private fun recoverPendingUploads() {
        for (entry in journalEntries()) {
            val uri = entry.toUri()
            runCatching {
                // Journal entries may outlive a successful publish if the process died immediately afterward.
                val removed = if (root == null) {
                    require(uri.toString().startsWith("$downloads/"))
                    val pending = resolver.query(uri, arrayOf(MediaStore.MediaColumns.IS_PENDING), null, null, null)
                        ?.use { it.moveToFirst() && it.getInt(0) == 1 } ?: return@runCatching
                    !pending || resolver.delete(uri, null, null) == 1
                } else {
                    val name = documentName(uri)
                    name == null || !name.matches(PARTIAL_NAME) || DocumentsContract.deleteDocument(resolver, uri)
                }
                if (removed) recordPending(uri, false)
            }
        }
    }

    override fun receive(name: String, input: InputStream, expectedSize: Long?, checkActive: () -> Unit,
        progress: (Long) -> Unit): FtpFile {
        val partial = if (root == null) {
            resolver.insert(downloads, ContentValues().apply {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$PHONE_FTP_PATH/")
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType(name))
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }) ?: throw IOException("无法在手机存储创建文件")
        } else {
            DocumentsContract.createDocument(resolver, root, "application/octet-stream", "Z8Transfer-upload-${UUID.randomUUID()}.part")
                ?: throw IOException("无法在目标目录创建文件，请检查外接盘和可用空间")
        }
        var published = false
        try {
            if (!recordPending(partial, true)) throw IOException("无法记录未完成的文件")
            val bytes = write(partial, input, expectedSize, checkActive, progress)
            checkActive()
            val file = if (root == null) {
                if (resolver.update(partial, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                        null, null) != 1) throw IOException("无法完成手机文件保存")
                published = true
                FtpFile(runCatching { documentName(partial) }.getOrNull() ?: name, bytes, partial.toString())
            } else {
                // The Android local storage provider chooses a unique name at rename time.
                val finalUri = DocumentsContract.renameDocument(resolver, partial, name)
                    ?: throw IOException("外接存储无法完成文件重命名，请检查连接和写入权限")
                published = true
                FtpFile(runCatching { documentName(finalUri) }.getOrNull() ?: name, bytes, finalUri.toString())
            }
            recordPending(partial, false)
            return file
        } finally {
            if (!published) {
                runCatching {
                    val deleted = if (root == null) resolver.delete(partial, null, null) == 1
                        else DocumentsContract.deleteDocument(resolver, partial)
                    if (deleted) recordPending(partial, false)
                }
            }
        }
    }

    private fun write(uri: Uri, input: InputStream, expectedSize: Long?, checkActive: () -> Unit, progress: (Long) -> Unit): Long {
        val descriptor = resolver.openFileDescriptor(uri, "rw") ?: throw IOException("无法打开目标文件")
        return ParcelFileDescriptor.AutoCloseOutputStream(descriptor).use { output ->
            val bytes = copyFtpUpload(input, output, expectedSize, checkActive, progress)
            descriptor.fileDescriptor.sync()
            val actual = descriptor.statSize
            if (actual >= 0 && actual != bytes) throw IOException("目标文件大小核对失败")
            bytes
        }
    }

    override fun rename(file: FtpFile, name: String): FtpFile {
        val uri = file.reference.toUri()
        if (root == null) {
            if (resolver.update(uri, ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType(name))
            }, null, null) != 1) throw IOException("手机文件重命名失败")
            return file.copy(name = runCatching { documentName(uri) }.getOrNull() ?: name)
        }
        val renamed = DocumentsContract.renameDocument(resolver, uri, name) ?: throw IOException("目标目录重命名失败")
        return file.copy(name = runCatching { documentName(renamed) }.getOrNull() ?: name, reference = renamed.toString())
    }

    private fun documentName(uri: Uri): String? =
        resolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    private fun mimeType(name: String): String =
        PhotoKind.fromName(name)?.mime ?: "application/octet-stream"

    private companion object {
        val PARTIAL_NAME = Regex("Z8Transfer-upload-[0-9a-f-]{36}\\.part")
    }
}
