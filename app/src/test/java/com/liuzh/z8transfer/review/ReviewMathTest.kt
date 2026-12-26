package com.liuzh.z8transfer.review

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],application=Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReviewMathTest {
    private fun img(w:Int=160,h:Int=120,c:Int=Color.WHITE)=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply{eraseColor(c)}
    @Test fun snowAndNightOnlyIndicatePreviewLimits(){
        val white=ReviewMath.exposure(img());assertEquals(1f,white.light,0f);assertEquals(0f,white.dark,0f);assertNull(white.suggestion)
        val dark=ReviewMath.exposure(img(c=Color.BLACK));assertEquals(1f,dark.dark,0f);assertNotEquals(white.mask.getPixel(0,0),dark.mask.getPixel(0,0))
        val mid=ReviewMath.exposure(img(c=Color.GRAY));assertEquals(0,mid.mask.getPixel(5,6))
    }
    @Test fun asymmetricTextureSuggestsRegionButUniformIsNotFocusFailure(){
        val a=img();for(y in 24 until 48)for(x in 96 until 128)a.setPixel(x,y,if(x%4<2)Color.BLACK else Color.WHITE)
        val spot=requireNotNull(ReviewMath.exposure(a).suggestion);assertEquals(.7f,spot.x,.001f);assertEquals(.3f,spot.y,.001f)
        assertTrue(ReviewMath.detail(img()).contains("不能"));assertTrue(ReviewMath.detail(img(4,4)).contains("偏少"))
    }
    @Test fun cropsProtectFacesAndManualSubjectOrDoNotOffer(){
        val face=Face(Frame(.03f,.1f,.27f,.64f),Spot(.09f,.3f),Spot(.21f,.3f),.9f)
        val safe=ReviewMath.crops(1500,1000,Spot(.20f,.45f),listOf(face))
        assertTrue(safe.any{it.title=="4:5"});assertTrue(safe.all{it.frame.encloses(face.frame)})
        val protected=ReviewMath.crops(1500,1000,Spot(.98f,.45f),listOf(face))
        assertEquals(listOf("原构图"),protected.map{it.title})
    }
    @Test fun nativePixelCropIsClampedAndNeverUpscaled(){
        val b=img(120,80,Color.BLUE);val p=makePatch(b,Spot(1f,0f),256,null)
        assertEquals(120,p.image.width);assertEquals(80,p.image.height);assertTrue(p.title.startsWith("预览"))
        assertEquals(android.graphics.Rect(80,0,120,40),ReviewMath.patchFrame(120,80,Spot(1f,0f),40))
        val original=img(20,20,Color.RED)
        val exact=makePatch(b,Spot(.5f,.5f),32){original}
        assertTrue(exact.title.startsWith("原图 100%")); assertSame(original,exact.image)
    }
    @Test fun realDecoderCropsFixtureInNativeCoordinates(){
        val b=img(200,100,Color.RED)
        for(y in 0 until 100)for(x in 100 until 200)b.setPixel(x,y,Color.BLUE)
        val bytes=ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG,100,it) }.toByteArray()
        val region=ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))){d,i,_->d.allocator=ImageDecoder.ALLOCATOR_SOFTWARE;d.crop=ReviewMath.patchFrame(i.size.width,i.size.height,Spot(.92f,.6f),32)}
        assertEquals(32,region.width);assertEquals(32,region.height);assertEquals(Color.BLUE,region.getPixel(16,16))
    }
    @Test fun originalModelIdentityIsPinned(){
        val ctx=ApplicationProvider.getApplicationContext<Application>()
        val bytes=ctx.assets.open("scoring/blaze_face_short_range.tflite").use{it.readBytes()}
        assertEquals(229746,bytes.size)
        val h=java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
        assertEquals("b4578f35940bf5a1a655214a1cce5cab13eba73c1297cd78e1a04c2380b0152f",h)
    }
}