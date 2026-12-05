package com.liuzh.z8transfer.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.liuzh.z8transfer.core.CameraPage
import com.liuzh.z8transfer.core.WifiProfile

@Composable
internal fun HomeWorkspace(connected: Boolean, page: CameraPage, profile: WifiProfile?, connecting: Boolean,
    modifier: Modifier, navigate: (CameraPage) -> Unit, configure: () -> Unit, ftp: (() -> Unit)?) {
    LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Text(if (connected) "相机已连接，选择功能" else if (page == CameraPage.HOME) "开始你的拍摄工作" else "准备进入${page.label}",
                style = MaterialTheme.typography.headlineSmall)
        }
        if (!connected) item {
            if (profile == null) Text("保存相机热点配置，后续可直接打开拍摄或照片页。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else Text(if (connecting) "正在连接 ${profile.ssid}" else "已保存 ${profile.ssid}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = configure, enabled = !connecting) { Text(if (profile == null) "配置相机 Wi-Fi" else "编辑连接配置") }
        }
        item { WorkspaceCard(1, "实时取景与拍摄", "实时画面、曝光参数和快门", { navigate(CameraPage.REMOTE) }) }
        item { WorkspaceCard(2, "浏览与导入相机文件", "预览、筛选、标记和下载原片", { navigate(CameraPage.PHOTOS) }) }
        if (ftp != null) item { WorkspaceCard(3, "自动收片", "相机拍摄后上传到手机或外接存储", ftp) }
    }
}

@Composable
private fun WorkspaceCard(icon: Int, title: String, description: String, open: () -> Unit) {
    Card(onClick = open, modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceContainer),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.primary) {
                Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) { NavigationSymbol(icon) }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
