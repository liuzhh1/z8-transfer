package com.liuzh.z8transfer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
internal fun StudioTips(scope: String, vararg tips: StudioTip, tint: Color = Color.Unspecified,
    showSummary: Boolean = true) {
    val settings = LocalStudioSettings.current ?: return
    val visible = tips.filterNot { it in settings.preferences.hiddenTips }
    var open by rememberSaveable(scope) { mutableStateOf(false) }
    if (visible.isEmpty()) return
    val action: @Composable () -> Unit = {
        TextButton(
            onClick = { open = true },
            modifier = Modifier.heightIn(min = 48.dp).testTag("studio-tips-open-$scope"),
        ) { Text("使用提示", color = tint) }
    }
    if (showSummary) {
        Surface(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tipTitle(visible.first()), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                action()
            }
        }
    } else action()
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("使用提示") },
        text = {
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                visible.forEach { tip ->
                    Text(tipTitle(tip), style = MaterialTheme.typography.titleSmall)
                    Text(tipBody(tip), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = {
                        if (visible.size == 1) open = false
                        settings.hideTip(tip)
                    }, modifier = Modifier.heightIn(min = 48.dp).testTag("studio-tip-hide-${tip.name}")) { Text("不再提示") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("完成") } },
        modifier = Modifier.testTag("studio-tips-panel-$scope"),
    )
}

private fun tipTitle(tip: StudioTip) = when (tip) {
    StudioTip.CONNECTION -> "先连接相机，再开始工作"
    StudioTip.SELECTION -> "长按照片进入选片"
    StudioTip.FILTER -> "先定加载范围，再筛选已显示的照片"
    StudioTip.DOWNLOAD -> "选好照片后下载原片"
    StudioTip.REMOTE -> "取景、调整曝光与拍摄"
    StudioTip.FTP -> "先选保存位置，再启动收片"
}

private fun tipBody(tip: StudioTip) = when (tip) {
    StudioTip.CONNECTION -> "可用 USB 或相机 Wi-Fi。保存相机热点后，下次可直接选择遥控或照片；如果 FTP 正在收片，请先停止收片。"
    StudioTip.SELECTION -> "长按一张照片后继续拖动，可以连续选择。底部操作栏会显示已选数量。"
    StudioTip.FILTER -> "加载范围决定从相机读取哪些文件；照片页的 RAW/JPEG 筛选只作用于已加载文件。"
    StudioTip.DOWNLOAD -> "选片后从底部栏下载。中断后重连并载入同一张卡的照片，待恢复任务可在照片页继续。"
    StudioTip.REMOTE -> "画面更新后可调整参数并拍照。触屏选焦仅在当前连接和相机支持时可用；提示框不等于机身已合焦。"
    StudioTip.FTP -> "启动后，把页面的地址、端口与账号填到相机的 FTP 配置中。先关闭相机的「上传后删除」，再试拍一张检查保存位置。"
}
