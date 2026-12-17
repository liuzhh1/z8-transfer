package com.liuzh.z8transfer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.liuzh.z8transfer.core.CameraPage
import com.liuzh.z8transfer.core.WifiProfile

@Composable
internal fun HomeWorkspace(connected: Boolean, page: CameraPage, profile: WifiProfile?, connecting: Boolean,
    modifier: Modifier, navigate: (CameraPage) -> Unit, configure: () -> Unit, ftp: (() -> Unit)?) {
    val palette = LocalStudioPalette.current
    val colors = palette.colors
    LazyColumn(
        modifier.fillMaxWidth().testTag("workspace"),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        item(key = "workspace-title") {
            Surface(color = colors.surfaceContainerLow, contentColor = colors.onSurface,
                border = BorderStroke(1.dp, colors.outlineVariant), shape = MaterialTheme.shapes.large) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(if (page == CameraPage.HOME) "拍摄工作台" else "准备进入${page.label}",
                            style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                        Text(if (connected) "取景、选片与导入原片" else "选择操作后，按提示连接相机。",
                            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.25f) {
                        StudioContactPrint(palette, Modifier.width(83.dp).height(54.dp))
                    }
                }
            }
        }
        item(key = "remote") {
            WorkspaceAction("遥控拍摄", "查看实时画面、调整曝光、释放快门", 1, true) { navigate(CameraPage.REMOTE) }
        }
        item(key = "photos") {
            WorkspaceAction("选片与下载", "筛选 RAW / JPEG、标记选片、下载原文件", 2, false) { navigate(CameraPage.PHOTOS) }
        }
        if (ftp != null) item(key = "ftp") {
            WorkspaceAction("FTP 自动收片", "接收相机上传，保存到手机或外接存储", 3, false, ftp)
        }
        if (!connected) item(key = "setup") {
            Surface(color = colors.surfaceContainerLow, shape = MaterialTheme.shapes.medium) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp)) {
                    Text(
                        when {
                            connecting && profile != null -> "正在连接 ${profile.ssid}"
                            profile != null -> "更换相机热点时，可在这里更新连接配置。"
                            else -> "可保存相机热点，下次无需重新输入。"
                        },
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    )
                    TextButton(onClick = configure, enabled = !connecting, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(if (profile == null) "配置相机 Wi-Fi" else "编辑连接配置")
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkspaceAction(title: String, description: String, icon: Int, featured: Boolean, open: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(
        onClick = open,
        modifier = Modifier.fillMaxWidth().heightIn(min = 70.dp).testTag("workspace-action-$icon"),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, if (featured) colors.primary else colors.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = if (featured) colors.primaryContainer else colors.surface,
            contentColor = if (featured) colors.onPrimaryContainer else colors.onSurface),
    ) {
        Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = MaterialTheme.shapes.small, color = if (featured) colors.primary else colors.secondaryContainer,
                contentColor = if (featured) colors.onPrimary else colors.onSecondaryContainer) {
                Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) { NavigationSymbol(icon) }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(description, style = MaterialTheme.typography.bodySmall,
                    color = if (featured) colors.onPrimaryContainer else colors.onSurfaceVariant)
            }
            Text("›", color = if (featured) colors.onPrimaryContainer else colors.onSurfaceVariant,
                style = MaterialTheme.typography.headlineSmall, modifier = Modifier.clearAndSetSemantics {})
        }
    }
}
