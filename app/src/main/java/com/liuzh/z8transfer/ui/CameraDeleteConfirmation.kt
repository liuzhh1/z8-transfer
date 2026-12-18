package com.liuzh.z8transfer.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.liuzh.z8transfer.core.CameraPhoto
import com.liuzh.z8transfer.core.DeletionPlan

@Composable
internal fun DeleteConfirmation(
    plan: DeletionPlan, enabled: Boolean, onClose: () -> Unit, onConfirm: () -> Unit,
    companions: List<CameraPhoto> = emptyList(), onConfirmFiles: ((List<CameraPhoto>) -> Unit)? = null,
) {
    var includeJpeg by remember(plan) { mutableStateOf(false) }
    val files = remember(plan, companions, includeJpeg) {
        (plan.files + if (includeJpeg) companions else emptyList()).distinctBy { it.key }
    }
    var acknowledged by remember(plan, files) { mutableStateOf(false) }
    var submitted by remember(plan) { mutableStateOf(false) }
    val actionable = enabled && !submitted
    AlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.testTag("camera-delete-dialog"),
        title = { Text("删除相机存储卡中的文件") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("此操作不可撤销。已下载到手机的副本会保留。", style = MaterialTheme.typography.bodyMedium)
                if (companions.isNotEmpty()) DeleteOption(
                    checked = includeJpeg, enabled = actionable,
                    description = "同时删除同名 JPEG",
                    label = "同时删除同卡同目录的同名 JPEG（${companions.size} 个）",
                    change = { includeJpeg = it },
                )
                Text(files.groupingBy { it.kind.label }.eachCount().entries.joinToString(" · ") { (format, count) -> "$format $count 个" },
                    style = MaterialTheme.typography.titleSmall, modifier = Modifier.testTag("camera-delete-scope"))
                LazyColumn(
                    Modifier.fillMaxWidth().heightIn(min = 32.dp, max = 146.dp).weight(1f, fill = false)
                        .testTag("camera-delete-file-list"),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(files, key = { it.key }) { file ->
                        Column {
                            Text(file.name, style = MaterialTheme.typography.labelLarge)
                            Text("${file.storageLabel}/${file.folder}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                DeleteOption(
                    checked = acknowledged, enabled = actionable,
                    description = "确认永久删除相机原文件",
                    label = "我确认这些相机原文件可以永久删除",
                    change = { acknowledged = it },
                )
                if (!enabled) Text("连接或任务状态已变化，请重新选择文件。",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (enabled && acknowledged && !submitted) {
                        submitted = true
                        onConfirmFiles?.invoke(files) ?: onConfirm()
                    }
                },
                enabled = actionable && acknowledged && files.isNotEmpty(),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.heightIn(min = 48.dp).testTag("camera-delete-commit"),
            ) { Text("永久删除 ${files.size} 个文件") }
        },
        dismissButton = {
            TextButton(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp).testTag("camera-delete-cancel")) { Text("取消") }
        },
    )
}

@Composable
private fun DeleteOption(
    checked: Boolean, enabled: Boolean, description: String, label: String, change: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = change)
            .semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, enabled = enabled, onCheckedChange = null)
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
    }
}
