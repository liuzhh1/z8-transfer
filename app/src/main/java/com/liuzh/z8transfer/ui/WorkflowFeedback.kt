package com.liuzh.z8transfer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.liuzh.z8transfer.AppState
import com.liuzh.z8transfer.core.TransferProgress

@Composable
internal fun ConnectionWorkflowStatus(state: AppState, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    if (!state.connecting) return
    val colors = MaterialTheme.colorScheme
    Surface(modifier.fillMaxWidth().padding(horizontal = 18.dp).testTag("connection-workflow-status"),
        shape = MaterialTheme.shapes.medium, color = colors.surfaceContainer, contentColor = colors.onSurface) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            val phase = if (state.cancellingConnection) "正在取消并释放连接…" else "正在连接相机"
            Text(phase, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            })
            if (!state.cancellingConnection && state.connectionMessage.isNotBlank()) {
                Text(state.connectionMessage, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp)
                .semantics { contentDescription = "相机连接进度" })
            TextButton(onClick = onCancel, enabled = !state.cancellingConnection,
                modifier = Modifier.heightIn(min = 48.dp).align(Alignment.End).testTag("cancel-connection")) {
                Text(if (state.cancellingConnection) "正在取消" else "取消连接")
            }
        }
    }
}

@Composable
internal fun TransferWorkflowStatus(p: TransferProgress) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().testTag("transfer-workflow-status"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(if (p.stopRequested) "正在停止下载…" else "正在下载原片",
            style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (p.totalFiles > 0) {
            val finished = p.finishedFiles.coerceIn(0, p.totalFiles)
            Text("已处理 ${finished} / ${p.totalFiles} 个文件", style = MaterialTheme.typography.bodySmall)
            LinearProgressIndicator(progress = { finished.toFloat() / p.totalFiles },
                modifier = Modifier.fillMaxWidth().testTag("transfer-file-count-progress")
                    .semantics { contentDescription = "整批文件进度" })
        } else {
            LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = "正在准备文件" })
        }
        if (p.currentName.isNotBlank()) {
            Text(p.currentName, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (p.currentSize > 0) {
                Text("当前文件 ${bytes(p.currentBytes)} / ${bytes(p.currentSize)}",
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    modifier = Modifier.testTag("transfer-current-bytes"))
            } else {
                Text("相机未提供当前文件大小", style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GalleryTransferResult(p: TransferProgress, retry: (() -> Unit)?, onDetails: () -> Unit, modifier: Modifier = Modifier) {
    if (p.running || (p.totalFiles == 0 && !p.stopped && p.saved + p.skipped + p.failed == 0)) return
    val colors = MaterialTheme.colorScheme
    val issue = p.failed > 0
    val title = when {
        p.stopped -> "下载已停止"
        issue -> "下载结束，有文件未保存"
        else -> "下载完成"
    }
    Surface(modifier.fillMaxWidth().testTag("gallery-transfer-result"), shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, if (issue) colors.error else colors.outlineVariant),
        color = if (issue) colors.errorContainer else colors.surfaceContainer,
        contentColor = if (issue) colors.onErrorContainer else colors.onSurface) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text("已保存 ${p.saved} · 已存在 ${p.skipped} · 失败 ${p.failed}", style = MaterialTheme.typography.bodySmall)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDetails,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("gallery-transfer-details")) {
                    Text("查看下载结果", color = LocalContentColor.current)
                }
                if (issue && retry != null) TextButton(onClick = retry,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("gallery-transfer-retry")) {
                    Text("重试失败项", color = LocalContentColor.current)
                }
            }
        }
    }
}
