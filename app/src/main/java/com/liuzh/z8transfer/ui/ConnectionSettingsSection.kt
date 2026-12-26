package com.liuzh.z8transfer.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.liuzh.z8transfer.core.ConnectionPolicy

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ConnectionSettingsSection(policy: ConnectionPolicy, change: (ConnectionPolicy) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("相机连接", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(value = policy.launchAuto, role = Role.Switch,
            onValueChange = { change(policy.copy(launchAuto = it)) }).testTag("global-auto-connect"),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("打开应用时自动连接", style = MaterialTheme.typography.bodyLarge)
                Text("已启用自动连接的 Wi-Fi 配置，或已授权的 USB 接入。关闭后仍可手动连接。",
                    style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = policy.launchAuto, onCheckedChange = null)
        }
        Text("每次连接超时", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ConnectionPolicy.secondsOptions.forEach { n -> FilterChip(selected = policy.seconds == n,
                onClick = { change(policy.copy(seconds = n)) }, label = { Text(n.toString() + " 秒") },
                modifier = Modifier.testTag("global-timeout-" + n)) }
        }
        Text("失败后的重试次数", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ConnectionPolicy.retriesOptions.forEach { n -> FilterChip(selected = policy.retries == n,
                onClick = { change(policy.copy(retries = n)) }, label = { Text(n.toString() + " 次") },
                modifier = Modifier.testTag("global-retries-" + n)) }
        }
        Text("最多尝试 " + policy.attempts + " 次（首次 + " + policy.retries + " 次重试）。用于 Wi-Fi 和 USB 建立会话，不改变下载超时。拒绝系统授权、取消或手动断开后不重试。设置对下一次连接生效。",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
