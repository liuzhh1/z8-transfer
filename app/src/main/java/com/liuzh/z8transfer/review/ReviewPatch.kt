package com.liuzh.z8transfer.review

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import com.liuzh.z8transfer.core.CameraPhoto
import com.liuzh.z8transfer.localphotos.AlbumAccess
import com.liuzh.z8transfer.localphotos.albumAccess
import kotlin.math.abs

internal data class Patch(val image:Bitmap,val title:String,val detail:String)
/** An actual JPEG/PNG/HEIF region, if the decoder exposes geometry consistent with the displayed preview. */
internal fun localOriginalRegion(context:Context,photo:CameraPhoto,preview:Bitmap,p:Spot,side:Int):Bitmap? {
    if(albumAccess(context)==AlbumAccess.NONE)return null
    val uri=Uri.parse(photo.storageIdentity)
    val type=context.contentResolver.getType(uri)
    if(type !in setOf("image/jpeg","image/png","image/heif","image/heic","image/webp"))return null
    return try {
        val bmp=ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver,uri)){d,info,_->
            val w=info.size.width;val h=info.size.height
            require(w>0 && h>0 && w.toLong()*h<=80_000_000 && abs(w.toDouble()/h/(preview.width.toDouble()/preview.height)-1)<.015)
            d.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
            d.crop=ReviewMath.patchFrame(w,h,p,side)
        }
        bmp.takeIf{it.width<=side && it.height<=side}
    }catch(_:Exception){null}catch(_:OutOfMemoryError){null}
}
internal fun makePatch(source:Bitmap,p:Spot,side:Int,original:(()->Bitmap?)?):Patch {
    val exact=original?.invoke()
    val rect=ReviewMath.patchFrame(source.width,source.height,p,side)
    val bm=exact?:Bitmap.createBitmap(source,rect.left,rect.top,rect.width(),rect.height())
    return Patch(bm,if(exact!=null)"原图 100% · 每个图像像素对应一个屏幕像素" else "预览像素 1:1 · 不是原图 100%", ReviewMath.detail(bm))
}