package com.liuzh.z8transfer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liuzh.z8transfer.core.CameraPage
import com.liuzh.z8transfer.core.WifiProfile

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeWorkspace(connected: Boolean, page: CameraPage, profile: WifiProfile?, connecting: Boolean,
    modifier: Modifier, navigate: (CameraPage) -> Unit, configure: () -> Unit, ftp: (() -> Unit)?,
    openUsb: (() -> Unit)? = null, onTransferCenter: (() -> Unit)? = null, hasTransferActivity: Boolean = false, connectionsEnabled: Boolean = true) {
    val palette = LocalStudioPalette.current
    val colors = palette.colors
    LazyColumn(
        modifier.fillMaxWidth().testTag("workspace"),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        item(key = "workspace-title") {
            Surface(color = colors.surfaceContainerLow, contentColor = colors.onSurface,
                border = BorderStroke(1.dp, colors.outlineVariant), shape = MaterialTheme.shapes.extraLarge) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val showIllustration = maxWidth >= 260.dp && LocalDensity.current.fontScale <= 1.25f
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("FIELD WORKSPACE", color = colors.primary, letterSpacing = 1.6.sp,
                                style = MaterialTheme.typography.labelSmall, modifier = Modifier.clearAndSetSemantics {})
                            Text(if (page == CameraPage.HOME) "拍摄工作台" else "准备进入${page.label}",
                                style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                            Text(when {
                                connected -> "从取景到原片交付"
                                connecting -> "相机连接中，可在上方取消"
                                else -> "按下方用途开始，连接可随后完成。"
                            }, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        if (showIllustration) StudioContactPrint(palette, Modifier.width(80.dp).height(51.dp))
                    }
                }
            }
        }
        item(key = "photos") {
            WorkspaceAction("选片与下载", "筛选 RAW / JPEG，标记并导入原文件", 2, "01", true) { navigate(CameraPage.PHOTOS) }
        }
        item(key = "remote") {
            WorkspaceAction("遥控拍摄", "实时监看、调节参数与释放快门", 1, "02", false) { navigate(CameraPage.REMOTE) }
        }
        if (ftp != null) item(key = "ftp") {
            WorkspaceAction("FTP 自动收片", "由相机上传，保存到手机或外接存储", 3, "03", false, ftp)
        }
        if (onTransferCenter != null && !hasTransferActivity) item(key = "transfer-centre") {
            TextButton(onClick = onTransferCenter, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .testTag("workspace-transfer-center")) { Text("查看传输任务") }
        }
        if (!connected) item(key = "setup") {
            Surface(color = colors.surfaceContainerLow, shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, colors.outlineVariant)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("连接方式", style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                    Text(when {
                        connecting && profile != null -> "正在连接 ${profile.ssid}"
                        profile != null -> "可重用已保存的相机热点，换机时可修改配置。"
                        else -> "无线请先加入相机热点；有线请连接支持数据传输的 USB 线。"
                    }, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = configure, enabled = connectionsEnabled && !connecting, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(if (profile == null) "配置相机 Wi-Fi" else "编辑连接配置")
                        }
                        if (openUsb != null) TextButton(onClick = openUsb, enabled = connectionsEnabled && !connecting,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("workspace-usb-connect")) { Text("用 USB 连接") }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkspaceAction(title: String, description: String, icon: Int, index: String, featured: Boolean, open: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(onClick = open, modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).testTag("workspace-action-$icon"),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, if (featured) colors.primary else colors.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = if (featured) colors.primaryContainer else colors.surface,
            contentColor = if (featured) colors.onPrimaryContainer else colors.onSurface),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 11.dp), horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = MaterialTheme.shapes.medium, color = if (featured) colors.primary else colors.secondaryContainer,
                contentColor = if (featured) colors.onPrimary else colors.onSecondaryContainer) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { NavigationSymbol(icon) }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(description, style = MaterialTheme.typography.bodySmall,
                    color = if (featured) colors.onPrimaryContainer else colors.onSurfaceVariant)
            }
            if (LocalDensity.current.fontScale <= 1.25f) Text(index, letterSpacing = 1.sp,
                style = MaterialTheme.typography.labelSmall, color = if (featured) colors.onPrimaryContainer else colors.onSurfaceVariant,
                modifier = Modifier.clearAndSetSemantics {})
        }
    }
}
