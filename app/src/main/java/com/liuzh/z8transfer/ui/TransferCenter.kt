package com.liuzh.z8transfer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.liuzh.z8transfer.AppState
import com.liuzh.z8transfer.core.CameraPage

private fun AppState.transferCaption(): String = when {
    progress.running && progress.stopRequested -> "正在停止，已保存的文件会保留"
    progress.running && progress.totalFiles == 0 -> "正在准备原文件"
    progress.running -> "正在下载 · 已处理 ${progress.finishedFiles.coerceIn(0, progress.totalFiles)} / ${progress.totalFiles} 项"
    pendingDownloadCount > 0 -> "${pendingDownloadCount} 个文件待恢复"
    progress.failed > 0 -> "${progress.failed} 个文件未保存"
    progress.stopped -> "下载已停止"
    progress.totalFiles > 0 -> "最近一次 · 已保存 ${progress.saved} 项"
    else -> "暂无下载任务"
}

@Composable
internal fun TransferCenterEntry(state: AppState, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onOpen, color = colors.surfaceContainer, contentColor = colors.onSurface,
        shape = MaterialTheme.shapes.large, border = BorderStroke(1.dp, colors.outlineVariant),
        modifier = modifier.fillMaxWidth().heightIn(min = 58.dp).testTag("transfer-center-entry")) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text("传输任务", style = MaterialTheme.typography.labelLarge)
                Text(state.transferCaption(), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            Text("查看", style = MaterialTheme.typography.labelLarge, color = colors.primary)
        }
    }
}

@Composable
internal fun TransferCenterDialog(state: AppState, onClose: () -> Unit, onStop: () -> Unit, onResume: () -> Unit,
    onRetry: () -> Unit, onResults: () -> Unit, onOpenPhotos: () -> Unit) {
    val p = state.progress
    val colors = MaterialTheme.colorScheme
    val canResume = state.connected && state.page == CameraPage.PHOTOS && state.photosCurrent && state.storageReady && !state.busy
    val hasResult = !p.running && (p.totalFiles > 0 || p.stopped || p.saved + p.skipped + p.failed > 0)
    AlertDialog(onDismissRequest = onClose, modifier = Modifier.testTag("transfer-center-dialog"),
        title = { Text("传输任务", modifier = Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 470.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (p.running) {
                    TransferWorkflowStatus(p)
                    OutlinedButton(onClick = onStop, enabled = !p.stopRequested,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("transfer-center-stop")) {
                        Text(if (p.stopRequested) "正在停止后续…" else "完成当前文件后停止")
                    }
                } else {
                    Text(state.transferCaption(), style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    if (state.pendingDownloadCount > 0) {
                        Text(when {
                            !state.connected -> "重新连接原相机并读取对应存储卡后，可继续未完成的下载。"
                            state.page != CameraPage.PHOTOS || !state.photosCurrent -> "先在照片页加载对应存储卡。"
                            !state.storageReady -> "请先恢复手机目标存储的访问权限。"
                            state.busy -> "请等待当前相机操作结束。"
                            else -> "继续下载前会核对相机及文件。已保存的原片不会重复导入。"
                        }, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                        Button(onClick = onResume, enabled = canResume,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("resume-downloads")) { Text("恢复下载") }
                    }
                    if (state.page != CameraPage.PHOTOS) OutlinedButton(onClick = onOpenPhotos,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("transfer-center-open-gallery")) { Text("前往照片") }
                    if (hasResult) {
                        HorizontalDivider(color = colors.outlineVariant)
                        Text("最近一次下载", style = MaterialTheme.typography.titleSmall)
                        Text("已保存 ${p.saved} · 已存在 ${p.skipped} · 失败 ${p.failed}", style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = onResults, modifier = Modifier.heightIn(min = 48.dp)) { Text("查看文件结果") }
                        if (p.failed > 0 && state.page == CameraPage.PHOTOS) TextButton(onClick = onRetry,
                            enabled = state.connected && state.storageReady && !state.busy,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("transfer-center-retry")) { Text("重试失败项") }
                    }
                    if (!hasResult && state.pendingDownloadCount == 0) {
                        Text("在照片页选择原文件后，这里会显示下载、停止和最近结果。FTP 收片仍从工作台进入。",
                            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp)
            .testTag("transfer-center-close")) { Text("完成") } },
    )
}

@Composable
internal fun DownloadScopeDialog(visibleCount: Int, hiddenCount: Int, plannedCount: Int, canDownload: Boolean,
    onDownloadAll: () -> Unit, onKeepVisible: () -> Unit, onClose: () -> Unit) {
    AlertDialog(onDismissRequest = onClose, modifier = Modifier.testTag("download-scope-dialog"),
        title = { Text("确认下载范围") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("当前筛选显示 ${visibleCount} 个已选文件，另有 ${hiddenCount} 个已选文件被筛选隐藏。")
                Text("按当前 RAW / JPEG 配对设置，共会下载 ${plannedCount} 个原文件。",
                    style = MaterialTheme.typography.bodyMedium)
                if (visibleCount > 0) OutlinedButton(onClick = onKeepVisible,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("download-keep-visible")) {
                    Text("仅保留当前可见的选片")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDownloadAll, enabled = canDownload,
            modifier = Modifier.heightIn(min = 48.dp).testTag("download-confirm-all")) { Text("下载全部选中项") } },
        dismissButton = { TextButton(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp)) { Text("返回") } },
    )
}
