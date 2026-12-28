package com.liuzh.z8transfer.pixelshift

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal data class MergeState(val busy:Boolean=false,val text:String="",val percent:Int=0,val output:Uri?=null)
internal object PixelShiftMerge {
    private val state_=MutableStateFlow(MergeState())
    val state=state_.asStateFlow()
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private var job:Job?=null
    @Synchronized fun start(ctx:Context,uris:List<Uri>){
        if(job?.isCompleted==false)return
        if(Build.SUPPORTED_ABIS.none{it=="arm64-v8a"}){state_.value=MergeState(text="离线 RAW 合成需要 64 位 ARM 设备");return}
        if(uris.size !in setOf(4,8,16,32)||uris.distinct().size!=uris.size){state_.value=MergeState(text="请选择同组且不重复的 4、8、16 或 32 张原始 NEF");return}
        state_.value=MergeState(true,"正在检查原片",0)
        val started=scope.launch {
            val app=ctx.applicationContext;val res=app.contentResolver
            val parent=File(app.cacheDir,"z8-pixelshift");var pending:Uri?=null;var published=false
            try {
                if(parent.exists())check(parent.deleteRecursively()){"无法清理上次合成缓存"}
                check(parent.mkdirs()){"无法创建合成缓存"}
                val scale=if(uris.size>=16)2 else 1
                val rawBytes=8280L*5520*2
                val outBytes=8256L*5504*6*scale*scale
                val min=uris.size*rawBytes+outBytes+240L*1024*1024
                require(parent.usableSpace>=min){"可用空间不足，建议至少预留 %.1f GB".format(Locale.ROOT,min/1e9)}
                val meta=mutableListOf<ShiftMeta>();val rows=mutableListOf<File>();var decoded:DoubleArray?=null
                for((i,u) in uris.withIndex()){
                    ensureActive()
                    val current=File(parent,"input.nef")
                    state_.value=MergeState(true,"读取原片 "+(i+1)+"/"+uris.size,i*60/uris.size)
                    val input=res.openInputStream(u)?:error("无法打开所选原片")
                    input.use{src->current.outputStream().buffered().use{dst->
                        val buf=ByteArray(256*1024);var len=0L
                        while(true){ensureActive();val n=src.read(buf);if(n<0)break
                            check(n>0){"读取中断"};len+=n;require(len<=200L*1024*1024){"原片尺寸超出 Z8 FX 无损 RAW 范围"};dst.write(buf,0,n)}
                    }}
                    val info=ShiftMeta.read(current)
                    require(info.count==uris.size){"这组需要 "+info.count+" 帧，当前选择 "+uris.size+" 帧"}
                    if(meta.isNotEmpty()){val f=meta.first();require(f.burst==info.burst && f.firstShutter==info.firstShutter && f.serial==info.serial && info.index !in meta.map{it.index}){"混入不同序列或重复帧"}}
                    meta+=info
                    val spool=File(parent,"raw-"+i);val specs=ShiftNative.unpack(current.path,spool.path)
                    if(decoded==null)decoded=specs else require(decoded.contentEquals(specs)){"帧之间的传感器参数或白平衡不一致"}
                    require(spool.length()==rawBytes){"RAW 解码缓存不完整"}
                    rows+=spool;check(current.delete()){"临时文件清理失败"}
                }
                val order=ShiftMeta.verify(meta);val f=meta[order.first()];val m=checkNotNull(decoded)
                val dx=order.map{meta[it].dx};val dy=order.map{meta[it].dy}
                val width=f.crop[2]*scale;val height=f.crop[3]*scale
                val header=dngHeader(width,height,f.orientation,m)
                ensureActive()
                val stamp=SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.ROOT).format(Date())
                val name="Z8_PS_"+stamp+"_"+uris.size+"f.dng"
                val values=ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME,name);put(MediaStore.MediaColumns.MIME_TYPE,"image/x-adobe-dng")
                    put(MediaStore.MediaColumns.RELATIVE_PATH,"Pictures/Z8Transfer/PixelShift")
                    put(MediaStore.MediaColumns.IS_PENDING,1)
                }
                val uri=res.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),values)?:error("无法在相册创建结果")
                pending=uri
                val task=currentCoroutineContext()[Job]!!
                res.openFileDescriptor(uri,"w")?.use{fd->
                    ShiftNative.raster(order.map{rows[it].path}.toTypedArray(),m,
                        dx.map{it-dx.min()}.toIntArray(),dy.map{it-dy.min()}.toIntArray(),
                        f.black.toIntArray(),f.crop.toIntArray(),fd.fd,header,ShiftProgress { pct->
                            state_.value=MergeState(true,"重建原始彩色像素",60+pct*39/100);task.isActive
                        })
                    check(android.system.Os.fstat(fd.fileDescriptor).st_size==outBytes+header.size){"DNG 大小校验失败"}
                }?:error("无法写入相册")
                ensureActive()
                check(res.update(uri,ContentValues().apply{put(MediaStore.MediaColumns.IS_PENDING,0)},null,null)==1){"无法完成相册登记"}
                published=true
                state_.value=MergeState(false,"已保存 "+width+"×"+height+" 线性 DNG：Pictures/Z8Transfer/PixelShift/"+name,100,uri)
            } catch(t:CancellationException){state_.value=MergeState(text="已取消，原片保留")}
            catch(t:Exception){state_.value=MergeState(text=if(!isActive)"已取消，原片保留" else t.message?:"合成失败，原片未改动")}
            catch(_:UnsatisfiedLinkError){state_.value=MergeState(text="当前安装包缺少本机架构的 RAW 解码器")}
            finally {if(!published)pending?.let{runCatching{res.delete(it,null,null)}};parent.deleteRecursively()}
        }
        job=started
        started.invokeOnCompletion { error ->
            synchronized(this) {
                if (job === started && error is CancellationException && state_.value.busy)
                    state_.value=MergeState(text="已取消，原片保留")
            }
        }
    }
    @Synchronized fun cancel(){job?.cancel()}
}

