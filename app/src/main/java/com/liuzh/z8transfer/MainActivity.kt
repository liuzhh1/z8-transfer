package com.liuzh.z8transfer

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Column
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.liuzh.z8transfer.transfer.TransferService
import com.liuzh.z8transfer.ftp.FtpActivity
import com.liuzh.z8transfer.ui.Z8Screen
import com.liuzh.z8transfer.ui.StudioSettingsTheme
import com.liuzh.z8transfer.ui.PrivacyNotice
import com.liuzh.z8transfer.ui.PrivacyActions
import com.liuzh.z8transfer.ui.Z8Theme
import com.liuzh.z8transfer.core.DeletionPlan
import com.liuzh.z8transfer.core.WifiProfile
import com.liuzh.z8transfer.ftp.FtpReceiverService
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : ComponentActivity() {
    private val z8App get() = application as Z8Application
    private val controller get() = z8App.controller
    private val usbManager get() = getSystemService(UsbManager::class.java)
    private val permissionAction get() = "$packageName.USB_PERMISSION"
    private var candidates by mutableStateOf<List<UsbDevice>>(emptyList())
    private var retryAfterPermission = false
    private var resumeAfterPermission = false
    private var profileRequest: Job? = null
    private val connectionPolicies by lazy { com.liuzh.z8transfer.core.ConnectionPolicyStore(this) }
    private var startupConsumed = false
    private var startupDispatch: Job? = null
    private var pendingUsbPermissionId: Int? = null
    private val wifiPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (!z8App.privacyAccepted) return@registerForActivityResult
        if (grants[wifiPermissionName()] == true) controller.state.value.savedWifiProfile?.let { requestProfileConnection(it) }
        else {
            controller.pauseAutoConnection()
            controller.showError("自动连接需要 Wi-Fi 访问权限，可在应用权限设置中允许后重试")
        }
    }
    private val notificationsPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (!z8App.privacyAccepted) return@registerForActivityResult
        beginDownload(retryAfterPermission, resumeAfterPermission)
    }
    private val permissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!z8App.privacyAccepted || intent.action != permissionAction) return
            val device = IntentCompat.getParcelableExtra(intent, UsbManager.EXTRA_DEVICE, UsbDevice::class.java) ?: return
            if (pendingUsbPermissionId != device.deviceId) return
            pendingUsbPermissionId = null
            val attached = usbManager.deviceList.values.firstOrNull { it.deviceName == device.deviceName && it.deviceId == device.deviceId }
            if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false) && attached != null && usbManager.hasPermission(attached)) {
                controller.connect(attached)
            } else controller.showError("未获得相机 USB 权限，请点击连接并允许访问")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startupConsumed = savedInstanceState?.getBoolean("startup_connection_consumed") ?: false
        pendingUsbPermissionId = savedInstanceState?.getInt("pending_usb_id", -1)?.takeIf { it >= 0 }
        retryAfterPermission = savedInstanceState?.getBoolean("retryAfterPermission") ?: false
        resumeAfterPermission = savedInstanceState?.getBoolean("resumeAfterPermission") ?: false
        enableEdgeToEdge()
        ContextCompat.registerReceiver(this, permissionReceiver, IntentFilter(permissionAction), ContextCompat.RECEIVER_NOT_EXPORTED)
        setContent {
            val privacyAccepted by z8App.privacyConsent.collectAsStateWithLifecycle()
            if (!privacyAccepted || !z8App.privacyAccepted) {
                Z8Theme { PrivacyNotice(z8App.privacyDeclined, z8App::acceptPrivacy, z8App::declinePrivacy) }
            } else {
                val camera = remember { controller }
                val initialCameraState = remember(camera) { camera.state.value }
                val lowLightFlow = remember(camera) { camera.state.map { it.remote.open }.distinctUntilChanged() }
                val lowLight by lowLightFlow.collectAsStateWithLifecycle(initialValue = initialCameraState.remote.open)
                val idleFlow = remember(camera) {
                    camera.state.map { !it.busy && !it.connected }.distinctUntilChanged()
                }
                val idle by idleFlow.collectAsStateWithLifecycle(initialValue = !initialCameraState.busy && !initialCameraState.connected)
                val ftpStatus by FtpReceiverService.status.collectAsStateWithLifecycle()
                val privacyActions = PrivacyActions(
                    canWithdraw = idle && !ftpStatus.active,
                    openSystemPermissions = ::openAppPermissions,
                    withdraw = ::withdrawPrivacy,
                )
                StudioSettingsTheme(lowLightChrome = lowLight, privacyActions = privacyActions, onStartupToggle = { enabled ->
                    startupConsumed = true
                    if (!enabled) { startupDispatch?.cancel(); camera.pauseActiveStartupConnection() }
                }) {
                    Z8Screen(camera, onConnect = ::discover, onDownload = ::download,
                        onDelete = ::beginDeletion, onImmersiveChange = ::setViewerImmersive,
                        onWifiSettings = ::openWifiSettings, onFtp = ::openFtp,
                        onProfileConnect = { requestProfileConnection(it) }, onResumeDownloads = { requestDownload(false, true) })
                    if (candidates.isNotEmpty()) AlertDialog(
                        onDismissRequest = { candidates = emptyList() },
                        title = { Text("选择相机") },
                        text = { Column { candidates.forEach { device ->
                            TextButton(onClick = { candidates = emptyList(); requestConnection(device) }) {
                                Text("${device.productName ?: "Nikon 相机"} · USB ${device.deviceId}")
                            }
                        } } },
                        confirmButton = {},
                    )
                }
            }
        }
        if (z8App.privacyAccepted && savedInstanceState == null) handleAttach(intent)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                z8App.privacyConsent.collectLatest { accepted ->
                    if (!accepted) return@collectLatest
                    val camera = controller
                    camera.setForeground(true)
                    camera.state.collect { state ->
                        val profile = state.savedWifiProfile
                        if (profile != null && com.liuzh.z8transfer.core.shouldAutoJoin(connectionPolicies.read(), startupConsumed,
                            z8App.privacyAccepted, profile.autoConnect, state.wifiProfileReady, state.autoConnectPaused,
                            state.connected || state.busy, hasWifiPermission(), FtpReceiverService.status.value.active)) {
                            startupConsumed = true
                            requestProfileConnection(profile, automatic = true)
                        }
                    }
                }
            }
        }
    }

    private fun withdrawPrivacy(): Boolean {
        if (!z8App.privacyAccepted) return true
        if (controller.state.value.let { it.busy || it.connected } || FtpReceiverService.status.value.active) return false
        profileRequest?.cancel()
        candidates = emptyList()
        return z8App.withdrawPrivacy()
    }

    private fun openAppPermissions() {
        if (!z8App.privacyAccepted) return
        try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
        catch (_: Exception) { controller.showError("请在手机系统设置中手动管理 Z8 Transfer 的权限") }
    }

    private fun wifiPermissionName() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.NEARBY_WIFI_DEVICES
        else Manifest.permission.ACCESS_FINE_LOCATION

    private fun hasWifiPermission() = ContextCompat.checkSelfPermission(this, wifiPermissionName()) == PackageManager.PERMISSION_GRANTED

    private fun requestProfileConnection(profile: WifiProfile, automatic: Boolean = false) {
        if (!z8App.privacyAccepted) return
        if (profileRequest?.isActive == true) {
            if (automatic) return
            profileRequest?.cancel()
        }
        startupConsumed = true
        if (!automatic) pendingUsbPermissionId = null
        val initialPage = controller.state.value.page
        profileRequest = lifecycleScope.launch {
            try {
                if (automatic) delay(400L)
                else controller.saveWifiProfile(profile)
                ensureActive()
                val state = controller.state.first { !it.switchingPage }
                if (!z8App.privacyAccepted || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) || state.busy || FtpReceiverService.status.value.active) return@launch
                if (automatic && (state.page != initialPage || !connectionPolicies.read().launchAuto || state.connected || state.autoConnectPaused || profile != state.savedWifiProfile)) return@launch
                if (!hasWifiPermission()) {
                    if (!automatic) wifiPermission.launch(if (Build.VERSION.SDK_INT >= 33) arrayOf(wifiPermissionName())
                        else arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
                    return@launch
                }
                if (!automatic) controller.resumeAutoConnection()
                controller.connectWifiProfile(profile, automatic)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                if (!z8App.privacyAccepted) return@launch
                controller.pauseAutoConnection()
                controller.showError("保存或连接 Wi-Fi 失败：${error.message}")
            }
        }
        if (automatic) startupDispatch = profileRequest
    }

    private fun discover() {
        if (!z8App.privacyAccepted) return
        val devices = usbManager.deviceList.values.filter { it.vendorId == 0x04b0 }
        when (devices.size) {
            0 -> controller.showError("未检测到 Nikon 相机。请使用支持数据传输的 USB 线连接 Z8 的数据接口，并开启手机 OTG（如有此开关）")
            1 -> requestConnection(devices.single())
            else -> candidates = devices
        }
    }

    private fun openFtp() {
        if (!z8App.privacyAccepted) return
        controller.pauseAutoConnection()
        profileRequest?.cancel()
        pendingUsbPermissionId = null
        if (controller.state.value.connecting) controller.cancelConnection()
        startActivity(Intent(this, FtpActivity::class.java))
    }

    private fun openWifiSettings() {
        if (!z8App.privacyAccepted) return
        try { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
        catch (_: Exception) { controller.showError("无法打开系统设置，请手动在手机设置中连接相机 Wi-Fi 后返回") }
    }

    private fun requestConnection(device: UsbDevice, automatic: Boolean = false) {
        if (!z8App.privacyAccepted) return
        if (controller.state.value.busy) return
        startupConsumed = true
        profileRequest?.cancel()
        if (!automatic) controller.pauseAutoConnection()
        if (usbManager.hasPermission(device)) controller.connect(device, automatic) else {
            // Package-scoped mutable intent lets the USB system supply its result extras.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            val result = PendingIntent.getBroadcast(this, device.deviceId, Intent(permissionAction).setPackage(packageName), flags)
            pendingUsbPermissionId = device.deviceId
            usbManager.requestPermission(device, result)
        }
    }

    private fun download(retryFailures: Boolean) = requestDownload(retryFailures, false)

    private fun requestDownload(retryFailures: Boolean, resume: Boolean) {
        if (!z8App.privacyAccepted) return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            retryAfterPermission = retryFailures
            resumeAfterPermission = resume
            notificationsPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else beginDownload(retryFailures, resume)
    }

    private fun beginDownload(retryFailures: Boolean, resume: Boolean = false) {
        if (!z8App.privacyAccepted) return
        if (!controller.queueDownload(retryFailures, resume)) return
        try {
            ContextCompat.startForegroundService(this, Intent(this, TransferService::class.java))
        } catch (error: Exception) {
            controller.failToStart("无法启动下载：${error.message}")
        }
    }

    private fun beginDeletion(plan: DeletionPlan) {
        if (!z8App.privacyAccepted) return
        if (!controller.queueDeletion(plan)) return
        try {
            ContextCompat.startForegroundService(this, Intent(this, TransferService::class.java).setAction(TransferService.ACTION_DELETE))
        } catch (error: Exception) { controller.failToStart("无法启动删除任务：${error.message}") }
    }

    private fun setViewerImmersive(enabled: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (enabled) hide(WindowInsetsCompat.Type.systemBars()) else show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun handleAttach(intent: Intent?) {
        if (z8App.privacyAccepted && !controller.state.value.connected && !controller.state.value.busy && !controller.state.value.autoConnectPaused && connectionPolicies.read().launchAuto && intent?.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) {
            val device = IntentCompat.getParcelableExtra(intent, UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
            if (device?.vendorId == 0x04b0) {
                if (usbManager.hasPermission(device)) requestConnection(device, automatic = true)
                else controller.showError("USB 相机已接入，请点击连接相机并按系统提示授权")
            }
        }
    }

    override fun onStart() { super.onStart() }
    override fun onStop() { if (z8App.privacyAccepted) controller.setForeground(false); super.onStop() }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); handleAttach(intent) }
    override fun onSaveInstanceState(outState: Bundle) { outState.putBoolean("startup_connection_consumed", startupConsumed); outState.putInt("pending_usb_id", pendingUsbPermissionId ?: -1); outState.putBoolean("retryAfterPermission", retryAfterPermission); outState.putBoolean("resumeAfterPermission", resumeAfterPermission); super.onSaveInstanceState(outState) }
    override fun onDestroy() { unregisterReceiver(permissionReceiver); super.onDestroy() }
}
