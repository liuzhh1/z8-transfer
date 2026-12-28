package com.liuzh.z8transfer.pixelshift

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable internal fun PixelShiftPanel(){
    val ctx=LocalContext.current
    val state by PixelShiftMerge.state.collectAsState()
    var dialog by rememberSaveable {mutableStateOf(false)}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()){ uris->
        if(uris.isNotEmpty()){dialog=true; PixelShiftMerge.start(ctx,uris)}
    }
    TextButton(onClick={dialog=true},modifier=Modifier.testTag("pixel-shift-open")){
        Text(if(state.busy)"像素偏移合成 "+state.percent+"%" else "像素偏移合成")
    }
    if(dialog) AlertDialog(onDismissRequest={dialog=false},title={Text("像素偏移合成")},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("选择同组 4、8、16 或 32 张 Nikon Z8 原始 NEF；无需按拍摄顺序选择。仅支持 FX 大尺寸无损压缩，HE/HE★ 不支持。")
            Text("4/8 张保留原尺寸，16/32 张输出双倍宽高。保存为线性 DNG，不覆盖原片。请用三脚架拍摄静止主体；移动物体可能有重影。")
            if(state.busy) LinearProgressIndicator(progress={state.percent/100f},modifier=Modifier.fillMaxWidth())
            if(state.text.isNotEmpty())Text(state.text,style=MaterialTheme.typography.bodySmall)
            state.output?.let { uri ->
                TextButton(onClick={
                    val view=Intent(Intent.ACTION_VIEW).setDataAndType(uri,"image/x-adobe-dng")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    try { ctx.startActivity(view) }
                    catch(_:ActivityNotFoundException){Toast.makeText(ctx,"没有支持 DNG 的查看器，可从上述文件夹打开",Toast.LENGTH_LONG).show()}
                }){Text("打开合成文件")}
            }
        }
    },confirmButton={if(state.busy) TextButton(onClick={PixelShiftMerge.cancel()}){Text("取消合成")}
        else Button(onClick={picker.launch(arrayOf("*/*"))},modifier=Modifier.testTag("pixel-shift-pick")){Text("选择原始 NEF")}},
        dismissButton={TextButton(onClick={dialog=false}){Text(if(state.busy)"收起" else "关闭")}})
}

