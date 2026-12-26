package com.liuzh.z8transfer.ui

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.liuzh.z8transfer.core.CameraPhoto
import com.liuzh.z8transfer.core.PhotoKind
import com.liuzh.z8transfer.review.*
import kotlinx.coroutines.*
import java.util.Locale
import kotlin.math.*

private val reviewLane=Dispatchers.IO.limitedParallelism(1)
private data class Evidence(val tone:Tone,val faces:List<Face>,val detectorAvailable:Boolean)
@Composable
internal fun ReviewEntry(photo:CameraPhoto,bitmap:Bitmap?,local:Boolean,enabled:Boolean,score:String?,
                        requestScore:(()->Unit)?=null) {
    var opened by remember(photo.importKey){mutableStateOf(false)}
    TextButton(onClick={opened=true},enabled=enabled && bitmap!=null,
        modifier=Modifier.testTag(if(local)"local-review" else "camera-review")){ Text("选片助手") }
    if(opened && bitmap!=null && enabled) key(photo.importKey,bitmap){
        ReviewDialog(photo,bitmap,local,score,requestScore){opened=false}
    }
    LaunchedEffect(enabled,bitmap){if(!enabled || bitmap==null)opened=false}
}

@Composable
private fun ReviewDialog(photo:CameraPhoto,image:Bitmap,local:Boolean,score:String?,requestScore:(()->Unit)?,close:()->Unit){
    val ctx=LocalContext.current.applicationContext
    var evidence by remember{mutableStateOf<Evidence?>(null)}
    var error by remember{mutableStateOf(false)}
    var chosen by remember{mutableStateOf<Spot?>(null)}
    var showTone by remember{mutableStateOf(false)}
    var crop by remember{mutableStateOf("原构图")}
    var showCrop by remember{mutableStateOf(true)}
    var showPatch by remember{mutableStateOf(false)}
    var patch by remember{mutableStateOf<Patch?>(null)}
    var patchSide by remember{mutableIntStateOf(0)}
    var patchError by remember{mutableStateOf(false)}
    LaunchedEffect(image){
        try{evidence=withContext(reviewLane){
            require(!image.isRecycled && min(image.width,image.height)>=16)
            val tone=ReviewMath.exposure(image);ensureActive()
            val faces=try{PortraitDetector.find(ctx,image)}catch(_ :Exception){null}catch(_:LinkageError){null}
            Evidence(tone,faces.orEmpty(),faces!=null)
        }}catch(c:CancellationException){throw c}catch(_:Exception){error=true}catch(_:OutOfMemoryError){error=true}
    }
    val data=evidence
    val face=data?.faces?.firstOrNull()
    val auto=face?.eye1?:data?.tone?.suggestion
    val selected=chosen?:auto
    val frames=remember(image,selected,data){ReviewMath.crops(image.width,image.height,selected,data?.faces.orEmpty())}
    val frame=frames.firstOrNull{it.title==crop}?:frames.first()
    val effective=if(showCrop)frame.frame else Frame.FULL
    val point=selected?:Spot(.5f,.5f)
    LaunchedEffect(image,point,patchSide,showPatch){
        patch=null;patchError=false
        if(showPatch && patchSide>0)try{
            patch=withContext(reviewLane){makePatch(image,point,patchSide,
                if(local && photo.kind!=PhotoKind.RAW) ({localOriginalRegion(ctx,photo,image,point,patchSide)}) else null)}
        }catch(c:CancellationException){throw c}catch(_:Exception){patchError=true}catch(_:OutOfMemoryError){patchError=true}
    }
    Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false)){
        Surface(Modifier.fillMaxSize().testTag("review-sheet")){
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=16.dp)){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Text("离线选片助手",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    TextButton(onClick=close){Text("返回照片")}
                }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Text(photo.name,style=MaterialTheme.typography.titleMedium)
                    Text((if(local)"手机相册" else "相机预览")+" · "+image.width+" × "+image.height+
                        (if(photo.kind==PhotoKind.RAW)" · RAW 仅看可解码预览" else "")+" · 只读",style=MaterialTheme.typography.labelMedium)
                    ReviewCanvas(image,if(showTone)data?.tone?.mask else null,data?.faces.orEmpty(),selected,effective){chosen=it}
                    Text("轻点画面指定主体。黄色十字是建议查看的位置，不是相机记录的对焦点。",style=MaterialTheme.typography.bodySmall)
                    if(data==null)Text(if(error)"预览不足或内存受限，请换一张较大的照片。" else "正在本机分析预览…")
                    else {
                        Text("曝光风险",style=MaterialTheme.typography.titleMedium)
                        Text(String.format(Locale.ROOT,"近白 %.1f%% · 近黑 %.1f%%",100*data.tone.light,100*data.tone.dark))
                        FilterChip(showTone,{showTone=!showTone},label={Text("显示红色高光 / 蓝色暗部")},modifier=Modifier.testTag("review-tone"))
                        Text("颜色仅标记预览里可能丢细节的位置，并不判定曝光错误。雪地、灯光与夜空要结合拍摄意图。",style=MaterialTheme.typography.bodySmall)
                        HorizontalDivider()
                        Text("主体与细节",style=MaterialTheme.typography.titleMedium)
                        Text(when{chosen!=null->"当前检查：手选主体";face!=null->"当前建议：近景人像眼部";auto!=null->"当前建议：局部对比度较高区域";else->"没有可靠候选，请轻点主体；默认检视中心。"})
                        Text(if(!data.detectorAvailable)"此设备未能运行人像模型，仍可手选。"
                            else if(face==null)"未检测到可靠的近景人脸；风景、远处人物可手选。"
                            else "BlazeFace 提示 "+data.faces.size+" 张近景人脸。脸框和眼位是估计，不代表合焦。",style=MaterialTheme.typography.bodySmall)
                        FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                            if(face!=null){
                                AssistChip({chosen=face.eye1},{Text("检查眼位 1")})
                                AssistChip({chosen=face.eye2},{Text("检查眼位 2")})
                            }
                            if(chosen!=null)AssistChip({chosen=null},{Text("恢复建议")})
                            AssistChip({chosen=Spot(.5f,.5f)},{Text("选画面中心")})
                        }
                        OutlinedButton(onClick={showPatch=!showPatch},modifier=Modifier.testTag("review-inspect")){Text(if(showPatch)"收起像素精查" else "展开局部像素精查")}
                        if(showPatch){
                            Box(Modifier.fillMaxWidth().height(152.dp).background(Color.Black).onSizeChanged{
                                patchSide=minOf(512,it.width,it.height).coerceAtLeast(1)
                            },contentAlignment=Alignment.Center){
                                val bm=patch?.image
                                if(bm==null)Text(if(patchError)"无法读取，请另选位置" else "读取局部像素…",color=Color.White)
                                else Canvas(Modifier.fillMaxSize()){drawImage(bm.asImageBitmap(),dstOffset=IntOffset(((size.width-bm.width)/2).toInt(),((size.height-bm.height)/2).toInt()),dstSize=IntSize(bm.width,bm.height),filterQuality=FilterQuality.None)}
                            }
                            patch?.let{Text(it.title,style=MaterialTheme.typography.labelLarge);Text(it.detail)}
                        }
                        HorizontalDivider()
                        Text("构图对照",style=MaterialTheme.typography.titleMedium)
                        FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                            frames.forEach{f->FilterChip(frame.title==f.title,{crop=f.title;showCrop=true},label={Text(f.title)},modifier=Modifier.testTag("review-crop-"+f.title))}
                        }
                        ReviewCanvas(image,null,data.faces,selected,effective,"review-crop-image"){chosen=it}
                        if(frame.frame!=Frame.FULL)TextButton(onClick={showCrop=!showCrop},modifier=Modifier.testTag("review-compare")){Text(if(showCrop)"对照：看原构图" else "对照：看裁剪建议")}
                        Text(frame.reason+" 仅显示参考框，不裁切或保存原片。",style=MaterialTheme.typography.bodySmall)
                    }
                    HorizontalDivider()
                    Text("NIMA 美学参考",style=MaterialTheme.typography.titleMedium)
                    Text(if(score!=null)"已有美学分 "+score+" / 10" else "还没有美学评分。曝光、主体细节与构图不会相加成一个虚构总分。")
                    if(score==null && requestScore!=null)OutlinedButton(onClick=requestScore){Text("计算美学参考分")}
                    Text("人像检测：Google BlazeFace Short Range（Apache 2.0），全部在手机处理；不识别人物身份。",style=MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(18.dp))
                }
            }
        }
    }
}
@Composable
private fun ReviewCanvas(bitmap:Bitmap,mask:Bitmap?,faces:List<Face>,p:Spot?,frame:Frame,tag:String="review-image",onPick:(Spot)->Unit){
    val setter by rememberUpdatedState(onPick)
    Canvas(Modifier.fillMaxWidth().height(228.dp).background(Color(0xff15171a)).testTag(tag)
        .semantics{contentDescription="照片与非破坏性分析标注；点击画面可指定主体"}
        .pointerInput(bitmap){detectTapGestures{off->
            val k=min(size.width.toFloat()/bitmap.width,size.height.toFloat()/bitmap.height);val w=bitmap.width*k;val h=bitmap.height*k
            val x=(off.x-(size.width-w)/2)/w;val y=(off.y-(size.height-h)/2)/h
            if(x in 0f..1f && y in 0f..1f)setter(Spot(x,y))
        }}){
        val k=min(size.width/bitmap.width,size.height/bitmap.height)
        val w=max(1,(bitmap.width*k).roundToInt());val h=max(1,(bitmap.height*k).roundToInt());val x=((size.width-w)/2).roundToInt();val y=((size.height-h)/2).roundToInt()
        fun pt(u:Float,v:Float)=Offset(x+u*w,y+v*h)
        fun box(f:Frame,color:Color)=drawRect(color,pt(f.l,f.t),Size((f.r-f.l)*w,(f.b-f.t)*h),style=Stroke(1.5.dp.toPx()))
        drawImage(bitmap.asImageBitmap(),dstOffset=IntOffset(x,y),dstSize=IntSize(w,h))
        if(mask!=null)drawImage(mask.asImageBitmap(),dstOffset=IntOffset(x,y),dstSize=IntSize(w,h),filterQuality=FilterQuality.None)
        if(frame!=Frame.FULL){
            val col=Color.Black.copy(alpha=.60f)
            drawRect(col,pt(0f,0f),Size(w.toFloat(),h*frame.t));drawRect(col,pt(0f,frame.b),Size(w.toFloat(),h*(1-frame.b)))
            drawRect(col,pt(0f,frame.t),Size(w*frame.l,h*(frame.b-frame.t)));drawRect(col,pt(frame.r,frame.t),Size(w*(1-frame.r),h*(frame.b-frame.t)))
            box(frame,Color.White)
        }
        faces.forEach{f->box(f.frame,Color.Cyan);listOf(f.eye1,f.eye2).forEach{drawCircle(Color.Cyan,2.dp.toPx(),pt(it.x,it.y))}}
        p?.let{val a=pt(it.x,it.y);val v=7.dp.toPx()
            for((color,stroke) in listOf(Color.Black to 4f,Color.Yellow to 2f)){
                drawLine(color,a-Offset(v,0f),a+Offset(v,0f),stroke);drawLine(color,a-Offset(0f,v),a+Offset(0f,v),stroke)
            }
        }
    }
}