package com.liuzh.z8transfer.review

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.*

/** Official short-range (128px, 896 fixed-size anchors); estimates portrait landmarks, not identity or camera AF. */
internal object PortraitDetector {
    fun find(ctx:Context,original:Bitmap):List<Face> {
        val model=ctx.assets.openFd("scoring/blaze_face_short_range.tflite").use{a->
            FileInputStream(a.fileDescriptor).use{it.channel.map(FileChannel.MapMode.READ_ONLY,a.startOffset,a.declaredLength)}
        }
        val size=128
        val scale=min(128f/original.width,128f/original.height)
        val fw=original.width*scale;val fh=original.height*scale
        val px=(128f-fw)/2;val py=(128f-fh)/2
        val img=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
        val col=IntArray(size*size)
        try{
            Canvas(img).apply{drawColor(Color.BLACK);drawBitmap(original,null,RectF(px,py,px+fw,py+fh),Paint(Paint.FILTER_BITMAP_FLAG))}
            img.getPixels(col,0,size,0,0,size,size)
        }finally{img.recycle()}
        val inp=ByteBuffer.allocateDirect(col.size*12).order(ByteOrder.nativeOrder())
        for(v in col) { inp.putFloat(((v ushr 16) and 255)/127.5f-1);inp.putFloat(((v ushr 8) and 255)/127.5f-1);inp.putFloat((v and 255)/127.5f-1) }
        inp.rewind()
        return Interpreter(model,Interpreter.Options().setNumThreads(1)).use{t->
            check(t.getInputTensor(0).shape().contentEquals(intArrayOf(1,128,128,3)))
            val boxId=(0 until t.outputTensorCount).single{t.getOutputTensor(it).shape().contentEquals(intArrayOf(1,896,16))}
            val clsId=(0 until t.outputTensorCount).single{t.getOutputTensor(it).shape().contentEquals(intArrayOf(1,896,1))}
            val coords=ByteBuffer.allocateDirect(896*16*4).order(ByteOrder.nativeOrder())
            val logits=ByteBuffer.allocateDirect(896*4).order(ByteOrder.nativeOrder())
            t.runForMultipleInputsOutputs(arrayOf(inp),mapOf(boxId to coords,clsId to logits))
            val candidates=mutableListOf<Face>()
            for(i in 0 until 896){
                val z=logits.getFloat(4*i)
                // Score >= 0.75: conservative threshold for displaying a focus suggestion.
                if(!z.isFinite() || z < 1.0986123f)continue
                val score=(1.0/(1.0+exp(-z.toDouble()))).toFloat()
                val small=i<512
                val n=if(small)16 else 8;val cell=if(small)i/2 else (i-512)/6
                val ax=(cell%n+.5f)*size/n;val ay=(cell/n+.5f)*size/n
                fun c(j:Int)=coords.getFloat((i*16+j)*4)
                fun x(j:Int)=((ax+c(j)-px)/fw).coerceIn(0f,1f)
                fun y(j:Int)=((ay+c(j)-py)/fh).coerceIn(0f,1f)
                val cx=ax+c(0);val cy=ay+c(1);val w=c(2);val h=c(3)
                if(!w.isFinite() || !h.isFinite() || w<=0 || h<=0 || cx !in px..px+fw || cy !in py..py+fh)continue
                val frame=Frame(((cx-w/2-px)/fw).coerceIn(0f,1f),((cy-h/2-py)/fh).coerceIn(0f,1f),
                    ((cx+w/2-px)/fw).coerceIn(0f,1f),((cy+h/2-py)/fh).coerceIn(0f,1f))
                val e1=Spot(x(4),y(5));val e2=Spot(x(6),y(7))
                if(frame.contains(e1) && frame.contains(e2)) candidates+=Face(frame,e1,e2,score)
            }
            val keep=mutableListOf<Face>()
            for(f in candidates.sortedByDescending{it.confidence}){
                if(keep.none{ overlap(it.frame,f.frame)>.30f })keep+=f
            }
            keep
        }
    }
    private fun overlap(a:Frame,b:Frame):Float {
        val inter=max(0f,min(a.r,b.r)-max(a.l,b.l))*max(0f,min(a.b,b.b)-max(a.t,b.t))
        return inter/((a.r-a.l)*(a.b-a.t)+(b.r-b.l)*(b.b-b.t)-inter).coerceAtLeast(.0001f)
    }
}