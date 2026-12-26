package com.liuzh.z8transfer.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal data class PrivacyActions(
    val canWithdraw: Boolean,
    val openSystemPermissions: () -> Unit,
    val withdraw: () -> Boolean,
)

internal val privacySections = listOf(
    "适用范围" to "Z8 Transfer 是面向相机的本地连接、照片导入、遥控与 FTP 收片工具。此说明适用于当前候选版。",
    "处理哪些信息、用于什么" to "使用相机功能时，应用处理相机设备与连接信息（设备名称、USB 信息、局域网地址及 Wi-Fi 配置）、相机照片和视频、文件名及拍摄元数据、预览画面和遥控参数。保存选择记录、导入进度、错误状态和偏好，用于提供所选功能及断点恢复。",
    "功能权限" to "连接相机时，USB 由 Android 系统授权；Android 13 及以上需要附近 Wi-Fi 设备权限来连接相机热点，旧系统连接流程可能需要位置权限。通知权限仅用于导入或收片的后台进度提示。选择外置目录时，Android 只授予选定目录的访问权限。未同意本说明时，应用不会启动相机发现、自动连接、导入或收片流程，也不会主动申请这些系统权限。",
    "浏览手机照片" to "在照片页主动进入本地照片后，可授权只读访问系统相册。Android 14 及以上可仅开放所选照片。应用不会修改或删除手机原片，不读取视频；本地照片与相机评分记录分开保存在手机。可在系统设置中撤销照片访问。" ,
    "本地 AI 选片" to "仅在您主动使用时，应用在手机上处理照片预览，生成美学参考分以及曝光、细节提示。离线模型随安装包提供，照片和评分不会上传。可选择读取缺失的相机缩略图，批量评分不读取整张原片。应用在本地缓存文件身份摘要、模型版本、输入分辨率及评分，供重连后复用；这些缓存与您的手动标记分开保存，不会据此自动删除照片。",
    "保存及传输位置" to "导入文件保存到手机媒体目录或您选择的本地存储目录。应用保留本地进度与连接配置；保存的 Wi-Fi 凭据使用系统密钥库加密。照片传输发生在手机与您连接的相机之间。本版不提供账号、广告、云相册或运营分析上报。FTP 默认是未加密的局域网协议，请只在可信网络使用；不要对公网开放收片端口。",
    "本地数据和您的选择" to "您可在相关工作台调整或删除已保存的 Wi-Fi 配置、管理系统权限、选择保存目录并管理自己导入的照片。隐私同意可在工作台设置中撤回；为避免丢失正在处理的文件，先停止任务并断开相机。撤回后不会再次启用相机功能，直到重新同意。它不会删除已导入照片、保存的配置或未完成的下载记录；这些仍保留在原有存储位置。",
    "候选版发行信息" to "当前是测试候选版。正式发行前须补全真实可核验的开发者主体、联系方式与一致的公开隐私政策链接。本说明不代表已通过应用商店审核。",
)

@Composable
internal fun PrivacyNotice(initiallyDeclined: Boolean, onAccept: () -> Boolean, onDecline: () -> Boolean) {
    var declined by rememberSaveable { mutableStateOf(initiallyDeclined) }
    var saveFailed by rememberSaveable { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 16.dp)
            .testTag("privacy-gate"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Z8 Transfer", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            if (declined) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("暂不启用相机工作台", style = MaterialTheme.typography.titleLarge)
                    Text("您已选择暂不同意。相机连接、照片导入与收片功能尚未启动，原有文件和设置将保留。", style = MaterialTheme.typography.bodyMedium)
                }
                Button(onClick = { declined = false }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("privacy-review")) {
                    Text("重新阅读隐私说明")
                }
            } else {
                Text("隐私说明", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).testTag("privacy-text"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) { PrivacyPolicyBody() }
                if (saveFailed) Text("无法保存该选择，请重试。", color = MaterialTheme.colorScheme.error)
                Button(onClick = { saveFailed = !onAccept() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("privacy-accept")) {
                    Text("同意并继续")
                }
                OutlinedButton(onClick = { onDecline(); declined = true; saveFailed = false },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("privacy-reject")) { Text("暂不同意") }
            }
        }
    }
}

@Composable
private fun PrivacyPolicyBody() {
    privacySections.forEach { (sectionTitle, description) ->
        Text(sectionTitle, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
internal fun PrivacySettingsSection(actions: PrivacyActions) {
    var showPolicy by rememberSaveable { mutableStateOf(false) }
    var showWithdrawal by rememberSaveable { mutableStateOf(false) }
    var actionFailed by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text("隐私与权限", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text("已同意当前隐私说明，可阅读或撤回。", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { showPolicy = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("privacy-settings-policy")) {
            Text("阅读隐私说明")
        }
        OutlinedButton(onClick = actions.openSystemPermissions, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("privacy-settings-permissions")) {
            Text("在系统中管理应用权限")
        }
        OutlinedButton(onClick = { showWithdrawal = true }, enabled = actions.canWithdraw,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("privacy-settings-withdraw")) { Text("撤回隐私同意") }
        if (!actions.canWithdraw) Text("请先停止导入、收片或遥控任务，并断开相机，再撤回同意。",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (actionFailed) Text("当前无法撤回，请确认任务已停止、相机已断开后重试。", color = MaterialTheme.colorScheme.error)
    }
    if (showPolicy) AlertDialog(onDismissRequest = { showPolicy = false },
        title = { Text("隐私说明") },
        text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { PrivacyPolicyBody() } },
        confirmButton = { TextButton(onClick = { showPolicy = false }) { Text("关闭") } })
    if (showWithdrawal) AlertDialog(onDismissRequest = { showWithdrawal = false },
        title = { Text("撤回隐私同意？") },
        text = { Text("相机工作台将停止使用，回到未同意界面。已经导入的文件、原有配置及下载记录不会被删除。") },
        confirmButton = { TextButton(onClick = { showWithdrawal = false; actionFailed = !actions.withdraw() },
            modifier = Modifier.testTag("privacy-withdraw-confirm")) { Text("确认撤回") } },
        dismissButton = { TextButton(onClick = { showWithdrawal = false }) { Text("取消") } })
}
