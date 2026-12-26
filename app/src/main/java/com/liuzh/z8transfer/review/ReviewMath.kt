package com.liuzh.z8transfer.review

import android.graphics.Bitmap
import kotlin.math.*

internal data class Spot(val x: Float,val y: Float)
internal data class Frame(val l: Float,val t: Float,val r: Float,val b: Float) {
    fun contains(p: Spot) = p.x in l..r && p.y in t..b
    fun encloses(o:Frame) = l <= o.l && t <= o.t && r >= o.r && b >= o.b
    companion object { val FULL=Frame(0f,0f,1f,1f) }
}
internal data class Face(val frame:Frame,val eye1:Spot,val eye2:Spot,val confidence:Float)
internal data class Tone(val dark:Float,val light:Float,val mask:Bitmap,val suggestion:Spot?)
internal data class Framing(val title:String,val frame:Frame,val reason:String)
internal object ReviewMath {
    private fun lum(v:Int)=(((v ushr 16 and 255)*54+(v ushr 8 and 255)*183+(v and 255)*19) ushr 8)
    fun exposure(original:Bitmap):Tone {
        val k=min(1.0,320.0/max(original.width,original.height))
        val w=max(1,(original.width*k).roundToInt()); val h=max(1,(original.height*k).roundToInt())
        val im=Bitmap.createScaledBitmap(original,w,h,true)
        val a=IntArray(w*h); im.getPixels(a,0,w,0,0,w,h); if(im !== original) im.recycle()
        val l=IntArray(a.size){lum(a[it])};var dark=0;var light=0
        var best=-1.0;var second=-1.0;var pos:Spot?=null
        for (by in 0..4) for (bx in 0..4) {
            var energy=0L;var n=0
            for(y in max(1,by*h/5) until min(h-1,(by+1)*h/5)) for(x in max(1,bx*w/5) until min(w-1,(bx+1)*w/5)) {
                val i=y*w+x; energy+=(abs(l[i+1]-l[i-1])+abs(l[i+w]-l[i-w])).coerceAtMost(160);n++
            }
            val score=energy.toDouble()/max(n,1)
            if(score>best){second=best;best=score;pos=Spot((bx+.5f)/5,(by+.5f)/5)}else if(score>second) second=score
        }
        for(i in a.indices) a[i]=when {
            l[i]>=250->{ light++;0xA8FF493B.toInt() }
            l[i]<=5->{ dark++;0xB442B8FF.toInt() }
            else -> 0
        }
        return Tone(dark.toFloat()/a.size,light.toFloat()/a.size,
            Bitmap.createBitmap(a,w,h,Bitmap.Config.ARGB_8888),pos.takeIf { best>=15 && best>second*1.18 })
    }
    fun crops(w:Int,h:Int,subject:Spot?,faces:List<Face>):List<Framing> {
        val original=Framing("原构图",Frame.FULL,"完整保留边缘与环境。")
        val p=subject?:faces.firstOrNull()?.let{Spot((it.frame.l+it.frame.r)/2,(it.frame.t+it.frame.b)/2)}?:Spot(.5f,.5f)
        val ar=w.toFloat()/h
        return listOf(original)+listOf("4:5" to .8f, "3:2" to 1.5f).mapNotNull { (title,ratio)->
            val cw=min(1f,ratio/ar);val ch=min(1f,ar/ratio)
            if(cw*ch<.30f || cw*ch>.985f) return@mapNotNull null
            val boxes=faces.map{ it.frame }+listOfNotNull(subject?.let { Frame(max(0f,it.x-.045f),max(0f,it.y-.045f),min(1f,it.x+.045f),min(1f,it.y+.045f)) })
            val lowX=max(0f,(boxes.maxOfOrNull{it.r}?:0f)-cw);val highX=min(1f-cw,boxes.minOfOrNull{it.l}?:1f)
            val lowY=max(0f,(boxes.maxOfOrNull{it.b}?:0f)-ch);val highY=min(1f-ch,boxes.minOfOrNull{it.t}?:1f)
            if(lowX>highX || lowY>highY)return@mapNotNull null
            val x=(p.x-cw/2).coerceIn(lowX,highX); val y=(p.y-ch/2).coerceIn(lowY,highY)
            Framing(title,Frame(x,y,x+cw,y+ch),when{ faces.isNotEmpty()->"保留检测到的人脸与已选主体，收紧边缘。";subject!=null->"保留所选位置及周围余量，收紧边缘。";else->"居中裁切比例预览；未指定主体，请核对边缘。"})
        }
    }
    fun patchFrame(w:Int,h:Int,p:Spot,side:Int):android.graphics.Rect {
        val pw=min(w,side.coerceAtLeast(1));val ph=min(h,side.coerceAtLeast(1))
        val x=(w*p.x-pw/2f).roundToInt().coerceIn(0,w-pw);val y=(h*p.y-ph/2f).roundToInt().coerceIn(0,h-ph)
        return android.graphics.Rect(x,y,x+pw,y+ph)
    }
    fun detail(bitmap:Bitmap):String {
        val w=bitmap.width;val h=bitmap.height
        if(min(w,h)<20)return "可用像素偏少，无法可靠判断。"
        val a=IntArray(w*h);bitmap.getPixels(a,0,w,0,0,w,h)
        var changes=0;var strong=0;var n=0
        for(y in 1 until h-1 step 2)for(x in 1 until w-1 step 2){
            val i=y*w+x;val v=abs(lum(a[i+1])-lum(a[i-1]))+abs(lum(a[i+w])-lum(a[i-w]))
            if(v>12)changes++;if(v>44)strong++;n++
        }
        return when { changes < n*.05 -> "这一区域纹理少，不能据此判断失焦。"
            strong > n*.10 -> "可见较强的亮度边缘；请放大核对细节，锐化或噪点也会形成边缘。"
            else -> "局部边缘较弱或过渡平缓；可改点眼睛、文字等有纹理的位置复核。" }
    }
}