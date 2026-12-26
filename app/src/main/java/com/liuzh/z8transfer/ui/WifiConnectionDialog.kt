package com.liuzh.z8transfer.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.shape.RoundedCornerShape
import com.liuzh.z8transfer.core.WifiEndpoint
import com.liuzh.z8transfer.core.WifiProfile
import com.liuzh.z8transfer.core.WifiSecurity

@Composable
internal fun WifiConnectionDialog(enabled: Boolean, initial: WifiEndpoint,
    onSettings: () -> Unit, onConnect: (WifiEndpoint) -> Unit, onDismiss: () -> Unit,
    initialProfile: WifiProfile? = null, onProfileConnect: ((WifiProfile) -> Unit)? = null,
    onForget: () -> Unit = {}) {
    var host by rememberSaveable { mutableStateOf(initial.host) }
    var port by rememberSaveable { mutableStateOf(initial.port.toString()) }
    var ssid by rememberSaveable { mutableStateOf(initialProfile?.ssid.orEmpty()) }
    var password by rememberSaveable { mutableStateOf(initialProfile?.password.orEmpty()) }
    var security by rememberSaveable { mutableStateOf(initialProfile?.security ?: WifiSecurity.WPA2) }
    var automatic by rememberSaveable { mutableStateOf(initialProfile?.autoConnect ?: true) }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var advanced by rememberSaveable { mutableStateOf(onProfileConnect == null || initial.host.isNotBlank() || initial.port != 15740) }
    val validHost = host.isBlank() || WifiEndpoint.isLocalIpv4(host.trim())
    val parsedPort = port.toIntOrNull()
    val validPort = parsedPort != null && parsedPort in 1..65535
    val profile = if (validHost && validPort) runCatching {
        WifiProfile(ssid, if (security == WifiSecurity.OPEN) "" else password, WifiEndpoint(host.trim(), parsedPort!!), security, automatic)
    }.getOrNull() else null
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(shape = RoundedCornerShape(24.dp), modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(0.94f)) {
            Column(Modifier.fillMaxWidth().heightIn(max = 720.dp).imePadding().padding(20.dp)) {
                Text("连接 Z8 Wi-Fi", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(16.dp))
                Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (onProfileConnect != null) {
                    Text("填写相机显示的热点名称和密码。保存后可直接进入拍摄或照片页，App 会请求连接该热点。首次按 Android 提示允许连接。")
                    OutlinedTextField(ssid, { ssid = it }, label = { Text("相机热点名称（SSID）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(password, { password = it }, label = { Text("热点密码") }, singleLine = true,
                        enabled = security != WifiSecurity.OPEN,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = { TextButton(onClick = { showPassword = !showPassword }) { Text(if (showPassword) "隐藏" else "显示") } },
                        modifier = Modifier.fillMaxWidth())
                    var securityMenu by remember { mutableStateOf(false) }
                    Box {
                        TextButton(onClick = { securityMenu = true }) { Text("加密方式 · ${security.label} ▾") }
                        DropdownMenu(securityMenu, { securityMenu = false }) {
                            WifiSecurity.entries.forEach { value -> DropdownMenuItem(text = { Text(value.label) },
                                onClick = { security = value; securityMenu = false }) }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(automatic, { automatic = it })
                        Text("允许此热点用于启动自动连接（同时受全局设置控制）")
                    }
                    if (initialProfile != null) TextButton(onClick = { onForget(); onDismiss() }) { Text("删除已保存配置") }
                } else {
                Text("1. 相机：网络菜单 → 连接至智能设备 → Wi-Fi 连接（AP 模式）→ 建立 Wi-Fi 连接。旧固件可能只显示「Wi-Fi 连接」。")
                Text("2. 手机：打开 Wi-Fi 设置，连接相机显示的热点并输入密码。若提示无法上网，选择保持连接，然后返回此 App。")
                OutlinedButton(onClick = onSettings, modifier = Modifier.fillMaxWidth()) { Text("打开手机 Wi-Fi 设置") }
                Text("3. 退出占用相机连接的 SnapBridge 等 App，点击下方连接。连接成功后即可选片、全屏预览和下载原文件。")
                }
                HorizontalDivider()
                TextButton(onClick = { advanced = !advanced }) { Text(if (advanced) "收起高级设置 ▴" else "高级设置（一般不用修改） ▾") }
                if (advanced) {
                OutlinedTextField(host, { host = it }, label = { Text("相机 IPv4 地址") },
                    placeholder = { Text("留空：自动使用热点网关") }, singleLine = true, isError = !validHost,
                    supportingText = { Text(if (validHost) "自动连接失败时可填写相机地址，如 192.168.1.1" else "请输入局域网 IPv4 地址") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(port, { port = it }, label = { Text("端口") }, singleLine = true,
                    isError = !validPort, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                Text("连接后可进入遥控拍摄或下载照片。Wi-Fi 删除和遥控功能会根据相机提供的能力开放。", style = MaterialTheme.typography.bodySmall)
                }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss) { Text("返回") }
                    if (onProfileConnect != null) Button(onClick = { onProfileConnect(profile!!)}, enabled = enabled && profile != null) { Text("保存并连接") }
                    else
                    TextButton(onClick = { onConnect(WifiEndpoint(host.trim(), parsedPort!!)) }, enabled = enabled && validHost && validPort) {
                        Text("连接 Wi-Fi 相机")
                    }
                }
                if (onProfileConnect != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onSettings) { Text("打开手机 Wi-Fi 设置") }
                    TextButton(onClick = { onConnect(WifiEndpoint(host.trim(), parsedPort!!)) }, enabled = enabled && validHost && validPort) { Text("使用当前 Wi-Fi") }
                }
            }
        }
    }
}
