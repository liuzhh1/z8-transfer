package com.liuzh.z8transfer.pixelshift

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/** Single-strip, little-endian 16-bit three-channel DNG LinearRaw. No demosaic or upscaling. */
internal fun dngHeader(w:Int,h:Int,orientation:Int,raw:DoubleArray):ByteArray{
    data class Tag(val id:Int,val type:Int,val count:Int,val data:ByteArray)
    val tags=mutableListOf<Tag>()
    fun buf(n:Int)=ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN)
    fun shorts(id:Int,vararg v:Int){tags+=Tag(id,3,v.size,buf(2*v.size).also{b->v.forEach{b.putShort(it.toShort())}}.array())}
    fun longs(id:Int,vararg v:Int){tags+=Tag(id,4,v.size,buf(4*v.size).also{b->v.forEach{b.putInt(it)}}.array())}
    fun ascii(id:Int,v:String){val bytes=(v+"\u0000").toByteArray(Charsets.US_ASCII);tags+=Tag(id,2,bytes.size,bytes)}
    fun ratios(id:Int,values:List<Double>,signed:Boolean){val b=buf(values.size*8)
        for(v in values){require(v.isFinite() && v in -1000.0..1000.0);b.putInt((v*1000000).roundToInt());b.putInt(1000000)}
        tags+=Tag(id,if(signed)10 else 5,values.size,b.array())}
    val raster=w.toLong()*h*6;require(raster in 1..Int.MAX_VALUE)
    longs(254,0);longs(256,w);longs(257,h);shorts(258,16,16,16);shorts(259,1);shorts(262,34892)
    ascii(271,"NIKON CORPORATION");ascii(272,"NIKON Z 8");longs(273,0);shorts(274,orientation)
    shorts(277,3);longs(278,h);longs(279,raster.toInt());shorts(284,1);ascii(305,"Z8Transfer Pixel Shift")
    tags+=Tag(50706,1,4,byteArrayOf(1,4,0,0));tags+=Tag(50707,1,4,byteArrayOf(1,1,0,0))
    ascii(50708,"Nikon Z 8 Pixel Shift");longs(50717,65535,65535,65535)
    ratios(50721,(11..19).map{raw[it]},true)
    require((8..10).all{raw[it]>0})
    ratios(50728,(8..10).map{raw[9]/raw[it]},false);shorts(50778,21)
    tags.sortBy{it.id};var off=8+2+tags.size*12+4
    val end=(off+tags.sumOf{if(it.data.size>4)(it.data.size+1)/2*2 else 0}+3)/4*4
    val out=buf(end);out.put(73).put(73).putShort(42).putInt(8).putShort(tags.size.toShort())
    for(t in tags){out.putShort(t.id.toShort()).putShort(t.type.toShort()).putInt(t.count)
        when {t.id==273->out.putInt(end);t.data.size<=4->out.put(t.data.copyOf(4))
            else->{out.putInt(off);t.data.copyInto(out.array(),off);off+=(t.data.size+1)/2*2}}}
    out.putInt(0);return out.array()
}

