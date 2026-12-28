package com.liuzh.z8transfer.pixelshift

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt

/** TIFF/MakerNote reads never trust offsets or allocate proportional to a tag count. */
internal data class ShiftMeta(val count:Int,val index:Int,val burst:Long,val firstShutter:Long,val serial:String,
    val dx:Int,val dy:Int,val crop:List<Int>,val black:List<Int>,val orientation:Int,val exposure:List<Byte>) {
    companion object {
        private fun ByteArray.bb() = ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN)
        private fun ByteArray.u32(offset:Int=0)=bb().getInt(offset).toLong() and 0xffffffffL
        private fun ByteArray.shortList()=bb().asShortBuffer().let { s->List(s.remaining()){s.get().toInt() and 65535} }
        fun read(file:File):ShiftMeta=RandomAccessFile(file,"r").use { r ->
            fun bytes(at:Long,n:Int,end:Long=r.length()):ByteArray {
                require(at>=0 && n in 0..8192 && at<=end-n) { "NEF 元数据边界无效" }
                return ByteArray(n).also {r.seek(at);r.readFully(it)}
            }
            data class Entry(val type:Int,val n:Long,val pos:Long,val len:Long)
            fun directory(base:Long,at:Long,end:Long):Map<Int,Entry> {
                val n=bytes(at,2,end).shortList().single()
                require(n in 1..512 && at+2+n*12L<=end){"NEF 目录不完整"}
                val result=mutableMapOf<Int,Entry>()
                for(i in 0 until n){
                    val e=at+2+i*12L; val b=bytes(e,12,end).bb(); val tag=b.short.toInt() and 65535
                    val type=b.short.toInt() and 65535;val count=b.int.toLong() and 0xffffffffL
                    val unit=when(type){1,2,6,7->1;3,8->2;4,9,11,13->4;5,10,12->8;else->continue}
                    val len=count*unit; val pos=if(len<=4)e+8 else base+(b.int.toLong() and 0xffffffffL)
                    if(pos<base || pos>end-len) continue
                    require(result.put(tag,Entry(type,count,pos,len))==null){"NEF 目录含有重复字段"}
                };return result
            }
            fun value(d:Map<Int,Entry>,t:Int,type:Int,n:Int?=null):ByteArray{
                val e=d[t]?:error("缺少 Z8 像素偏移元数据 (0x"+t.toString(16)+")")
                require(e.type==type && (n==null||e.n==n.toLong()) && e.len<=8192)
                return bytes(e.pos,e.len.toInt())
            }
            val h=bytes(0,8);require(h.copyOfRange(0,4).contentEquals(byteArrayOf(73,73,42,0))){"需要原始小端 Nikon NEF 文件"}
            val d=directory(0,h.u32(4),r.length());val model=value(d,0x110,2).toString(Charsets.US_ASCII).trimEnd('\u0000')
            require(model=="NIKON Z 8"){"目前仅支持 Nikon Z 8 原始像素偏移 NEF"}
            val ori=d[0x112]?.let{value(d,0x112,3,1).shortList().single()}?:1
            require(ori in 1..8)
            val ex=directory(0,value(d,0x8769,4,1).u32(),r.length())
            val m=ex[0x927c]?:error("原始 Nikon MakerNote 已丢失")
            require(m.type==7 && m.len>=18)
            val hdr=bytes(m.pos,18);require(hdr.copyOfRange(0,6).toString(Charsets.US_ASCII)=="Nikon\u0000" && hdr.copyOfRange(10,14).contentEquals(byteArrayOf(73,73,42,0))){"不支持的 Nikon 元数据版本"}
            val base=m.pos+10; val mk=directory(base,base+hdr.u32(14),m.pos+m.len)
            fun block(t:Int,n:Int):ByteArray=value(mk,t,7,n).also{require(it.copyOfRange(0,4).toString(Charsets.US_ASCII)=="0100"){"不支持的像素偏移信息版本"}}
            val mode=block(0x5e,28);val code=mode[4].toInt();require(code in 1..4){"所选照片不是像素偏移序列"}
            val count=4 shl (code-1);val b=block(0x56,16);val index=b.u32(8).toInt()
            require(index in 1..count && b.u32(12)==1L){"帧编号无效"}
            val firstCount=if(count==8||count==32)count/2 else count
            require(mode[5].toInt()==if(index<=firstCount)index else 16+index-firstCount){"序列编号不匹配"}
            val shift=block(0x54,20);val s=if(count>=16)2 else 1
            fun axis(off:Int):Int{
                val den=shift.u32(off+4); val num=shift.bb().getInt(off)
                require(den==256L && num in -4096..4096){"不支持的传感器位移"}
                val x= -num*s/256.0;val y=x.roundToInt()
                require(abs(x-y)<minOf(0.5,0.25*s)){"传感器位移偏差过大，未合成"};return y
            }
            val serial=value(mk,0x1d,2).toString(Charsets.US_ASCII).trimEnd('\u0000')
            require(serial.isNotBlank())
            val start=value(mk,0xa7,4,1).u32()-index+1;require(start>=0)
            val burst=b.u32(4);require((burst and 31)==2L)
            val crop=value(mk,0x45,3,4).shortList()
            require(crop==listOf(12,8,8256,5504)){"目前仅支持 FX 全画幅大尺寸 NEF"}
            val exposure=(value(ex,0x829a,5,1)+value(ex,0x829d,5,1)+value(ex,0x8827,3,1)+value(ex,0x920a,5,1)+value(mk,0x0c,5,4)).toList()
            ShiftMeta(count,index,burst,start,serial,axis(4),axis(12),crop,value(mk,0x3d,3,4).shortList(),ori,exposure)
        }
        fun verify(frames:List<ShiftMeta>):List<Int>{
            require(frames.isNotEmpty())
            val a=frames.first();require(frames.size==a.count){"缺帧：这组需要 "+a.count+" 张原始 NEF"}
            require(frames.all{ it.count==a.count && it.burst==a.burst && it.firstShutter==a.firstShutter && it.serial==a.serial &&
                it.crop==a.crop && it.orientation==a.orientation && it.exposure==a.exposure && it.black==a.black}){"混入不同组或曝光参数不一致的照片"}
            val order=frames.indices.sortedBy{frames[it].index}
            require(order.map{frames[it].index}==(1..a.count).toList()){"存在重复帧或缺帧"};return order
        }
    }
}

