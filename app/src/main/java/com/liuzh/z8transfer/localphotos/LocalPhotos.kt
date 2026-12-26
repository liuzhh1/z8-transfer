package com.liuzh.z8transfer.localphotos

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Size
import androidx.core.content.ContextCompat
import com.liuzh.z8transfer.core.CameraPhoto
import com.liuzh.z8transfer.core.PhotoKind
import com.liuzh.z8transfer.scoring.ScoreImage
import com.liuzh.z8transfer.scoring.ScoreSource
import java.util.Locale
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.roundToInt

internal enum class AlbumAccess { NONE, SELECTED, ALL }

internal fun albumPermissions(api: Int): Array<String> = when {
    api >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    api >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

internal fun albumAccess(context: Context): AlbumAccess {
    val permissions = albumPermissions(Build.VERSION.SDK_INT)
    fun has(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    return when {
        has(permissions.first()) -> AlbumAccess.ALL
        permissions.size == 2 && has(permissions[1]) -> AlbumAccess.SELECTED
        else -> AlbumAccess.NONE
    }
}

internal fun localEntry(uri: Uri, id: Long, title: String, mime: String, size: Long,
                        taken: Long, modified: Long, generation: Long): CameraPhoto {
    val ext = title.substringAfterLast('.', "").lowercase(Locale.ROOT)
    val kind = when {
        ext in setOf("nef", "dng", "nrw", "cr2", "cr3", "arw", "rw2", "orf", "raf", "pef") ||
            "dng" in mime || "raw" in mime -> PhotoKind.RAW
        ext in setOf("heic", "heif", "hif") || mime == "image/heic" || mime == "image/heif" -> PhotoKind.HEIF
        else -> PhotoKind.JPEG // Shared scorer's decoded-still input; display always uses real file name.
    }
    return CameraPhoto("local", "android-media-images", 0, uri.toString(), "手机", id.toInt(),
        "", title, size, taken, modified, kind, identityModifiedAt = "$modified:$generation")
}

internal const val LOCAL_PAGE = 96
internal data class LocalPage(val photos: List<CameraPhoto>, val more: Boolean)
internal val localCollection: Uri get() = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)

/** Read only the media index: never traverse shared-storage directories or open originals when listing. */
internal suspend fun listLocal(context: Context, limit: Int): LocalPage {
    if (albumAccess(context) == AlbumAccess.NONE) throw SecurityException()
    val gen = Build.VERSION.SDK_INT >= 30
    val projection = buildList {
        add(MediaStore.Images.Media._ID); add(MediaStore.Images.Media.DISPLAY_NAME); add(MediaStore.Images.Media.MIME_TYPE)
        add(MediaStore.Images.Media.SIZE); add(MediaStore.Images.Media.DATE_TAKEN); add(MediaStore.Images.Media.DATE_MODIFIED)
        add(MediaStore.Images.Media.VOLUME_NAME)
        if (gen) add(MediaStore.Images.Media.GENERATION_MODIFIED)
    }
    val args = Bundle().apply {
        putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(MediaStore.Images.Media.DATE_ADDED, MediaStore.Images.Media._ID))
        putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, ContentResolver.QUERY_SORT_DIRECTION_DESCENDING)
        putInt(ContentResolver.QUERY_ARG_LIMIT, limit + 1)
        putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "is_pending=0")
    }
    val result = ArrayList<CameraPhoto>(minOf(LOCAL_PAGE, limit))
    val cursor = context.contentResolver.query(localCollection, projection.toTypedArray(), args, null)
        ?: throw java.io.IOException("媒体库暂不可用")
    cursor.use { c ->
        while (result.size <= limit && c.moveToNext()) {
            currentCoroutineContext().ensureActive()
            val id = c.getLong(0)
            val volume = c.getString(6) ?: continue
            val uri = ContentUris.withAppendedId(MediaStore.Images.Media.getContentUri(volume), id)
            result.add(localEntry(uri, id, c.getString(1) ?: "照片 $id", c.getString(2).orEmpty(),
                c.getLong(3), c.getLong(4), c.getLong(5), if (gen) c.getLong(7) else 0L))
        }
    }
    return LocalPage(if (result.size > limit) result.take(limit) else result, result.size > limit)
}

internal fun targetDimensions(width: Int, height: Int, edge: Int): Pair<Int, Int> {
    if (maxOf(width,height) <= edge) return width.coerceAtLeast(1) to height.coerceAtLeast(1)
    val ratio = edge.toDouble() / maxOf(width,height)
    return (width * ratio).roundToInt().coerceAtLeast(1) to (height * ratio).roundToInt().coerceAtLeast(1)
}

/** Scale in the decoder, not after allocating a full camera image. RAW depends on the system codec/provider. */
internal fun localBitmap(context: Context, photo: CameraPhoto, edge: Int, thumbnail: Boolean): ScoreImage? {
    if (albumAccess(context) == AlbumAccess.NONE) return null
    val uri = Uri.parse(photo.storageIdentity)
    val resolver = context.contentResolver
    if (!thumbnail) {
        try {
            val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                val (w,h) = targetDimensions(info.size.width, info.size.height, edge)
                decoder.setTargetSize(w, h)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            return ScoreImage(bitmap, if (minOf(bitmap.width, bitmap.height) >= 384) ScoreSource.PREVIEW else ScoreSource.THUMBNAIL)
        } catch (_: OutOfMemoryError) { return null }
        catch (_: Exception) { /* system thumbnail may still exist for a RAW */ }
    }
    return try {
        val bmp: Bitmap = resolver.loadThumbnail(uri, Size(edge, edge), null)
        ScoreImage(bmp, ScoreSource.THUMBNAIL)
    } catch (_: Exception) { null }
    catch (_: OutOfMemoryError) { null }
}
