package com.liuzh.z8transfer.ftp

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.PersistableBundle
import android.provider.DocumentsContract
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.liuzh.z8transfer.ui.LocalStudioPalette
import com.liuzh.z8transfer.ui.StudioTip
import com.liuzh.z8transfer.ui.StudioTips
import com.liuzh.z8transfer.ui.StudioSettingsTheme
import com.liuzh.z8transfer.MainActivity
import com.liuzh.z8transfer.Z8Application
import java.security.SecureRandom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class FtpActivity : ComponentActivity() {
    private val preferences by lazy { getSharedPreferences("ftp-receiver", Context.MODE_PRIVATE) }
    private val password by lazy {
        preferences.getString("password", null) ?: (1..10).joinToString("") {
            random.nextInt(10).toString()
        }.also { value -> preferences.edit { putString("password", value) } }
    }
    private var destination by mutableStateOf<Uri?>(null)
    private var destinationLabel by mutableStateOf("")
    private var hosts by mutableStateOf<List<FtpAddress>>(emptyList())
    private var host by mutableStateOf("")
    private var port by mutableStateOf("2121")
    private var localError by mutableStateOf<String?>(null)
    private var loadingHosts by mutableStateOf(false)
    private var hostRefresh = 0

    private val selectDirectory = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null || FtpReceiverService.status.value.active) return@registerForActivityResult
        if (uri.authority != LOCAL_STORAGE_PROVIDER) {
            localError = "请在系统文件选择器中选择手机、SD 卡或 USB 存储的目录"
            return@registerForActivityResult
        }
        try {
            contentResolver.takePersistableUriPermission(uri, DIRECTORY_PERMISSIONS)
            saveDirectoryChoice(uri)
        } catch (_: SecurityException) {
            localError = "无法保留目录写入权限，请重新选择"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!canEnter()) return
        enableEdgeToEdge()
        destination = preferences.getString("directory", null)?.toUri()
        destinationLabel = label(destination)
        host = savedInstanceState?.getString("host") ?: FtpReceiverService.status.value.host
        port = savedInstanceState?.getString("port") ?: preferences.getString("port", "2121").orEmpty()
        setContent {
            StudioSettingsTheme {
                val status by FtpReceiverService.status.collectAsStateWithLifecycle()
                FtpPage(status)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!isFinishing && canEnter()) refreshAddresses()
    }

    private fun canEnter(): Boolean {
        if ((application as Z8Application).privacyAccepted) return true
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
        return false
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("host", host)
        outState.putString("port", port)
        super.onSaveInstanceState(outState)
    }

    private fun saveDirectoryChoice(uri: Uri?) {
        val previous = destination
        destination = uri
        destinationLabel = label(uri)
        preferences.edit { putString("directory", uri?.toString()) }
        localError = null
        if (previous != null && previous != uri) {
            // Keep a grant only if an interrupted upload in that folder still needs cleanup.
            val uncommitted = getSharedPreferences("ftp-partial-files", Context.MODE_PRIVATE)
                .getStringSet(previous.toString(), emptySet()).orEmpty()
            if (uncommitted.isEmpty()) runCatching { contentResolver.releasePersistableUriPermission(previous, DIRECTORY_PERMISSIONS) }
        }
    }

    private fun label(uri: Uri?): String = if (uri == null) PHONE_FTP_PATH else runCatching {
        val id = DocumentsContract.getTreeDocumentId(uri)
        val path = id.substringAfter(':', id).ifBlank { "根目录" }
        if (id.startsWith("primary:")) "手机存储 / $path" else "外部存储 / $path"
    }.getOrDefault("已选择目录，需重新授权")

    private fun refreshAddresses() {
        val request = ++hostRefresh
        loadingHosts = true
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { ftpAddresses(this@FtpActivity) } }
            if (request != hostRefresh) return@launch
            loadingHosts = false
            result.onSuccess { current ->
                hosts = current
                if (current.none { it.host == host }) host = current.firstOrNull()?.host.orEmpty()
            }.onFailure {
                localError = "读取网络地址失败：${it.localizedMessage}"
            }
        }
    }

    private fun startReceiver() {
        val number = port.toIntOrNull() ?: return
        localError = null
        preferences.edit { putString("port", port) }
        FtpReceiverService.start(this, host, number, password, destination)
    }

    @Composable
    private fun FtpPage(status: FtpStatus) {
        val colors = MaterialTheme.colorScheme
        val active = status.active
        val shownHost = if (active) status.host else host
        val shownPort = if (active) status.port.toString() else port
        val portValid = (port.toIntOrNull() ?: 0) in 1024..65535
        var copied by remember(shownHost, shownPort, status.phase) { mutableStateOf(false) }
        var showPassword by remember(shownHost, shownPort, status.phase) { mutableStateOf(false) }
        var seenSession by remember { mutableStateOf(false) }
        LaunchedEffect(status.phase) {
            if (status.phase != FtpPhase.IDLE) seenSession = true
        }
        Scaffold(containerColor = MaterialTheme.colorScheme.background, bottomBar = {
            Surface(color = colors.surfaceContainerHigh, contentColor = colors.onSurface, shadowElevation = 2.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp)) {
                    ReceiverControls(status)
                }
            }
        }) { insets ->
            LazyColumn(Modifier.fillMaxSize().padding(insets).statusBarsPadding(),
                contentPadding = PaddingValues(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("FTP 收片", style = MaterialTheme.typography.headlineMedium,
                                modifier = Modifier.semantics { heading() })
                            Text("照片从相机直接保存到手机或外接盘",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { finish() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("返回") }
                    }
                }
                item {
                    val palette = LocalStudioPalette.current
                    val listening = status.phase == FtpPhase.LISTENING
                    Surface(
                        modifier = Modifier.fillMaxWidth().testTag("ftp-receiver-overview"),
                        color = if (listening) palette.success else colors.surfaceContainer,
                        contentColor = if (listening) palette.onSuccess else colors.onSurface,
                        shape = MaterialTheme.shapes.large,
                        border = BorderStroke(1.dp, colors.outlineVariant),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val phaseTitle = when (status.phase) {
                                FtpPhase.STARTING -> "正在启动收片"
                                FtpPhase.LISTENING -> if (status.receiving != null) "正在接收文件" else "FTP 收片运行中"
                                FtpPhase.STOPPING -> "正在停止收片"
                                FtpPhase.IDLE -> if (seenSession || status.count > 0) "FTP 收片已停止" else "准备 FTP 收片"
                            }
                            Text(phaseTitle, style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite })
                            SelectionContainer {
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("服务器地址  ${shownHost.ifBlank { "未获取" }}", style = MaterialTheme.typography.bodyMedium)
                                    Text("端口  ${shownPort.ifBlank { "未填写" }}", style = MaterialTheme.typography.bodyMedium)
                                    Text("用户  ${CameraFtpServer.USER}", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            Text("保存到  $destinationLabel", style = MaterialTheme.typography.bodyMedium)
                            if (showPassword) Text("密码  $password", style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.testTag("ftp-visible-password"))
                            TextButton(onClick = { showPassword = !showPassword }, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text(if (showPassword) "隐藏密码" else "显示密码")
                            }
                        }
                    }
                }
                item { StudioTips("ftp", StudioTip.FTP) }
                item {
                    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = colors.surface, contentColor = colors.onSurface),
                        border = BorderStroke(1.dp, colors.outlineVariant)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FtpSectionTitle("保存位置")
                            Text(destinationLabel)
                            TextButton(enabled = !active, onClick = { selectDirectory.launch(destination) }) { Text("选择手机或外接盘目录") }
                            if (destination != null) TextButton(enabled = !active, onClick = { saveDirectoryChoice(null) }) { Text("使用默认目录") }
                        }
                    }
                }
                item {
                    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = colors.surface, contentColor = colors.onSurface),
                        border = BorderStroke(1.dp, colors.outlineVariant)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FtpSectionTitle("相机连接参数")
                            if (!active) {
                                Text("手机局域网地址", style = MaterialTheme.typography.labelLarge)
                                Column {
                                    TextButton(enabled = !loadingHosts, onClick = ::refreshAddresses) { Text("刷新") }
                                    TextButton(onClick = { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }) { Text("Wi-Fi 设置") }
                                }
                                if (hosts.isEmpty()) Text(if (loadingHosts) "正在读取地址…" else "连接 Wi-Fi 或打开手机热点后，刷新地址。")
                                hosts.forEach { entry ->
                                    FilterChip(selected = host == entry.host, onClick = { host = entry.host },
                                        label = { Text("${entry.host} · ${entry.label}") })
                                }
                                OutlinedTextField(value = port, onValueChange = { if (it.length <= 5 && it.all(Char::isDigit)) port = it },
                                    label = { Text("端口（1024–65535）") }, isError = !portValid, singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth())
                            }
                            Text("服务器类型 FTP · 被动模式开启 · 目标选主文件夹",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(enabled = shownHost.isNotBlank() && (active || portValid), onClick = {
                                val clip = ClipData.newPlainText("Z8 FTP", "FTP $shownHost:$shownPort\n用户 ${CameraFtpServer.USER}\n密码 $password")
                                clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
                                getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                                copied = true
                            }, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (copied) "已复制连接参数" else "复制连接参数") }
                        }
                    }
                }
                item { FtpSectionTitle("最近保存") }
                if (status.recent.isEmpty()) item {
                    Text("保存的照片会在这里显示", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(status.recent, key = { it.reference }) { file ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(file.name, style = MaterialTheme.typography.bodyMedium)
                        Text(Formatter.formatFileSize(this@FtpActivity, file.size), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider()
                }
                item {
                    Text("在 Z8 的「连接至 FTP 服务器」中新建配置，填入以上参数。连接成功后，在「选项」里打开「自动上传」，关闭「上传后删除」。",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 20.dp))
                }
            }
        }
    }

    @Composable
    private fun ReceiverControls(status: FtpStatus) {
        val camera by (application as Z8Application).controller.state.collectAsStateWithLifecycle()
        val portValid = (port.toIntOrNull() ?: 0) in 1024..65535
        when (status.phase) {
            FtpPhase.LISTENING -> Button(onClick = { FtpReceiverService.stop(this@FtpActivity) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("停止收片") }
            FtpPhase.STARTING, FtpPhase.STOPPING -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(if (status.phase == FtpPhase.STARTING) "正在启动…" else "正在停止并清理未完成文件…")
                if (status.phase == FtpPhase.STARTING) TextButton(onClick = { FtpReceiverService.stop(this@FtpActivity) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("取消启动") }
            }
            FtpPhase.IDLE -> Button(onClick = ::startReceiver, enabled = host.isNotBlank() && portValid && !loadingHosts && !camera.connected && !camera.busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("启动 FTP 收片") }
        }
        val message = when {
            status.receiving != null -> "正在接收 ${status.receiving} · ${Formatter.formatFileSize(this@FtpActivity, status.receivedBytes)}"
            status.phase == FtpPhase.LISTENING && status.camera != null -> "最近连接 ${status.camera} · 已保存 ${status.count} 个文件"
            status.phase == FtpPhase.LISTENING -> "等待相机连接"
            status.phase == FtpPhase.IDLE && loadingHosts -> "正在读取手机局域网地址…"
            status.phase == FtpPhase.IDLE && !portValid -> "先填写有效端口（1024–65535），再启动收片"
            status.phase == FtpPhase.IDLE && host.isBlank() -> "先连接 Wi-Fi 或打开热点，再刷新并选择局域网地址"
            status.phase == FtpPhase.IDLE && camera.connected -> "先断开相机遥控连接，再启动 FTP 收片"
            status.phase == FtpPhase.IDLE && camera.busy -> "等待当前相机操作完成，再启动收片"
            status.count > 0 -> "本次已保存 ${status.count} 个文件"
            else -> "手机未启动 FTP 收片"
        }
        if (status.phase == FtpPhase.LISTENING) {
            val palette = LocalStudioPalette.current
            Surface(Modifier.fillMaxWidth().padding(top = 6.dp), color = palette.success, contentColor = palette.onSuccess,
                shape = MaterialTheme.shapes.small) {
                Text(message, Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.bodySmall)
            }
        } else Text(message, modifier = Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        (localError ?: status.error)?.let {
            Text(it, color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        if (status.phase == FtpPhase.IDLE && camera.connected) {
            TextButton(enabled = !camera.busy, onClick = { (application as Z8Application).controller.disconnect() }) {
                Text("断开相机，切换到 FTP 收片")
            }
        }
    }

    private companion object {
        const val DIRECTORY_PERMISSIONS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val random = SecureRandom()
    }
}

@Composable
private fun FtpSectionTitle(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
}
