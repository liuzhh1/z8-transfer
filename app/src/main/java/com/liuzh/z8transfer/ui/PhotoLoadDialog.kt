package com.liuzh.z8transfer.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.liuzh.z8transfer.core.*
import java.time.LocalDate

@Composable
internal fun PhotoLoadDialog(initial: PhotoLoadOptions, cards: List<Pair<Int, String>>, enabled: Boolean,
    onApply: (PhotoLoadOptions) -> Unit, onDismiss: () -> Unit) {
    var period by rememberSaveable { mutableStateOf(initial.period) }
    var kind by rememberSaveable { mutableStateOf(initial.kind) }
    var storage by rememberSaveable { mutableStateOf(initial.storageId) }
    var name by rememberSaveable { mutableStateOf(initial.name) }
    var first by rememberSaveable { mutableStateOf((initial.firstDay ?: LocalDate.now()).toString()) }
    var last by rememberSaveable { mutableStateOf((initial.lastDay ?: LocalDate.now()).toString()) }
    val options = runCatching { PhotoLoadOptions(period, kind, storage, name,
        if (period == PhotoLoadPeriod.CUSTOM) LocalDate.parse(first) else null,
        if (period == PhotoLoadPeriod.CUSTOM) LocalDate.parse(last) else null) }.getOrNull()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(shape = RoundedCornerShape(24.dp), modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(.94f)) {
        Column(Modifier.heightIn(max = 720.dp).imePadding().padding(20.dp)) {
        Text("选择加载范围", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(16.dp))
        Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("先选日期和格式，再读取相机列表。加载途中也可使用已找到的文件。")
            Text("拍摄日期", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PhotoLoadPeriod.entries.forEach { value -> FilterChip(period == value, { period = value }, label = { Text(value.label) }) }
            }
            if (period == PhotoLoadPeriod.CUSTOM) {
                OutlinedTextField(first, { first = it }, label = { Text("开始日期 YYYY-MM-DD") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(last, { last = it }, label = { Text("结束日期 YYYY-MM-DD") }, singleLine = true, isError = options == null,
                    supportingText = { if (options == null) Text("请输入有效日期，结束日期不能早于开始日期") }, modifier = Modifier.fillMaxWidth())
            }
            Text("文件格式", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PhotoLoadKind.entries.forEach { value -> FilterChip(kind == value, { kind = value }, label = { Text(value.label) }) }
            }
            if (cards.isNotEmpty()) {
                var menu by remember { mutableStateOf(false) }
                Box {
                    TextButton(onClick = { menu = true }) { Text(cards.firstOrNull { it.first == storage }?.second ?: "所有存储卡") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("所有存储卡") }, onClick = { storage = null; menu = false })
                        cards.forEach { (id, label) -> DropdownMenuItem(text = { Text(label) }, onClick = { storage = id; menu = false }) }
                    }
                }
            }
            OutlinedTextField(name, { name = it }, label = { Text("文件名包含（可留空）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("日期按手机时区和相机文件时间判断。相机可能仍需逐项读取日期；未知日期可在「全部日期」中查看。", style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onDismiss) { Text("取消") }
        Button(onClick = { onApply(options!!) }, enabled = enabled && options != null, modifier = Modifier.testTag("apply-photo-load")) { Text("按条件加载") }
        }
        }
        }
    }
}
