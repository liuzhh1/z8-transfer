package com.liuzh.z8transfer.ftp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.liuzh.z8transfer.R
import com.liuzh.z8transfer.Z8Application
import com.liuzh.z8transfer.wifi.CameraWifiLock
import java.io.IOException
import java.net.BindException
import java.net.Inet4Address
import java.net.NetworkInterface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

internal data class FtpAddress(val ip: Inet4Address, val label: String) {
    val host: String get() = ip.hostAddress.orEmpty()
}

@Suppress("DEPRECATION")
internal fun ftpAddresses(context: Context): List<FtpAddress> {
    val choices = linkedMapOf<String, FtpAddress>()
    val manager = context.getSystemService(ConnectivityManager::class.java)
    manager.allNetworks.forEach { network ->
        val caps = manager.getNetworkCapabilities(network) ?: return@forEach
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return@forEach
        val links = manager.getLinkProperties(network) ?: return@forEach
        for (link in links.linkAddresses) {
            val ip = link.address as? Inet4Address ?: continue
            if (!ip.isLoopbackAddress && CameraFtpServer.isPrivatePeer(ip)) {
                val entry = FtpAddress(ip, if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) "Wi-Fi" else "以太网")
                choices[entry.host] = entry
            }
        }
    }
    // Hotspot interfaces may not be returned as ConnectivityManager networks.
    val prefixes = listOf("wlan", "wifi", "swlan", "ap", "softap", "eth", "usb", "rndis", "br")
    val interfaces = runCatching { NetworkInterface.getNetworkInterfaces()?.toList().orEmpty() }.getOrDefault(emptyList())
    interfaces.filter { iface -> prefixes.any { iface.name.startsWith(it) } }.forEach { iface ->
        iface.inetAddresses.toList().filterIsInstance<Inet4Address>().filter {
            !it.isLoopbackAddress && CameraFtpServer.isPrivatePeer(it)
        }.forEach { ip ->
            val entry = FtpAddress(ip, "局域网 · ${iface.name}")
            choices.putIfAbsent(entry.host, entry)
        }
    }
    return choices.values.toList()
}

internal data class FtpReceipt(val name: String, val size: Long, val reference: String)

internal enum class FtpPhase { IDLE, STARTING, LISTENING, STOPPING }

internal data class FtpStatus(
    val phase: FtpPhase = FtpPhase.IDLE,
    val host: String = "",
    val port: Int = 2121,
    val camera: String? = null,
    val receiving: String? = null,
    val receivedBytes: Long = 0,
    val count: Int = 0,
    val recent: List<FtpReceipt> = emptyList(),
    val error: String? = null,
) {
    val active: Boolean get() = phase != FtpPhase.IDLE
}

class FtpReceiverService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lock = Any()
    private var server: CameraFtpServer? = null
    private var destroyed = false
    private var started = false
    private var stopRequested = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: CameraWifiLock? = null
    private val notifications get() = getSystemService(NotificationManager::class.java)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!(application as Z8Application).privacyAccepted) return
        notifications.createNotificationChannel(NotificationChannel(CHANNEL, "Z8 FTP 收片", NotificationManager.IMPORTANCE_LOW))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!(application as Z8Application).privacyAccepted) {
            stopSelfResult(startId)
            return START_NOT_STICKY
        }
        if (intent?.action == STOP) {
            requestStop()
            if (!started) stopSelf()
            return START_NOT_STICKY
        }
        if (started) return START_NOT_STICKY
        val host = intent?.getStringExtra("host")
        val password = intent?.getStringExtra("password")
        val port = intent?.getIntExtra("port", 0) ?: 0
        if (host == null || password == null || port !in 1024..65535) {
            mutableStatus.value = FtpStatus(error = "FTP 启动设置不完整")
            stopSelf()
            return START_NOT_STICKY
        }
        started = true
        try {
            startForeground(NOTIFICATION_ID, notification(status.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            // The user starts and stops the receiver explicitly. Keep its network listener available with the screen off.
            wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Z8Transfer:Ftp").apply {
                setReferenceCounted(false)
                acquire(12L * 60 * 60 * 1000)
            }
            wifiLock = CameraWifiLock(this).also { it.acquire() }
        } catch (error: Exception) {
            finish("无法启动后台收片：${error.localizedMessage}")
            return START_NOT_STICKY
        }
        val tree = intent.getStringExtra("directory")?.toUri()
        scope.launch {
            val error = withContext(Dispatchers.IO) { runReceiver(host, port, password, tree) }
            finish(error)
        }
        scope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(2_000)
                if (status.value.phase == FtpPhase.LISTENING &&
                    runCatching { ftpAddresses(this@FtpReceiverService).none { it.host == host } }.getOrDefault(false)) {
                    mutableStatus.update { it.copy(error = "手机网络地址已变化，收片已停止。请刷新地址后重新启动") }
                    requestStop()
                    break
                }
            }
        }
        scope.launch {
            var previousCount = -1
            var previousPhase = FtpPhase.IDLE
            status.collect { state ->
                if (state.count != previousCount || state.phase != previousPhase) {
                    notifications.notify(NOTIFICATION_ID, notification(state))
                    previousCount = state.count
                    previousPhase = state.phase
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun runReceiver(host: String, port: Int, password: String, tree: Uri?): String? {
        return try {
            val ip = ftpAddresses(this).firstOrNull { it.host == host }?.ip
                ?: throw IOException("手机网络地址已变化，请刷新后重新启动")
            val destination = AndroidFtpDestination(this, tree)
            destination.prepare()
            val receiver = synchronized(lock) {
                if (destroyed || stopRequested) return null
                CameraFtpServer(ip, port, password, destination, ::onEvent).also {
                    server = it
                    mutableStatus.update { state -> state.copy(phase = FtpPhase.LISTENING) }
                }
            }
            receiver.use { it.serve() }
            null
        } catch (_: BindException) {
            "无法监听 $host:$port。请确认仍连接同一网络，或换一个端口"
        } catch (error: Exception) {
            if (synchronized(lock) { destroyed || stopRequested }) null
            else error.localizedMessage ?: "FTP 服务异常，请重新启动"
        }
    }

    private fun onEvent(event: FtpEvent) {
        mutableStatus.update { state ->
            if (state.phase != FtpPhase.LISTENING) return@update state
            when (event) {
                is FtpEvent.Login -> state.copy(camera = event.address)
                is FtpEvent.Progress -> state.copy(receiving = event.name, receivedBytes = event.bytes, error = null)
                is FtpEvent.Saved -> state.copy(receiving = null, receivedBytes = 0, count = state.count + 1,
                    recent = (listOf(FtpReceipt(event.file.name, event.file.size, event.file.reference)) + state.recent).take(20))
                is FtpEvent.Renamed -> state.copy(recent = state.recent.map {
                    if (it.reference == event.oldReference) it.copy(name = event.file.name, reference = event.file.reference) else it
                })
                is FtpEvent.Failure -> state.copy(receiving = null, receivedBytes = 0, error = event.message)
            }
        }
    }

    private fun requestStop() {
        synchronized(lock) {
            stopRequested = true
            mutableStatus.update { it.copy(phase = FtpPhase.STOPPING, receiving = null, receivedBytes = 0) }
            server?.close()
        }
    }

    private fun finish(error: String?) {
        synchronized(lock) { server = null }
        scope.cancel()
        mutableStatus.update { it.copy(phase = FtpPhase.STOPPING, receiving = null, receivedBytes = 0, error = error ?: it.error) }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        synchronized(lock) {
            destroyed = true
            server?.close()
        }
        scope.cancel()
        wakeLock?.let { if (it.isHeld) it.release() }
        wifiLock?.close()
        if (status.value.active) mutableStatus.update { it.copy(phase = FtpPhase.IDLE, receiving = null, receivedBytes = 0) }
        super.onDestroy()
    }

    private fun notification(state: FtpStatus): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, FtpActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, FtpReceiverService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_transfer)
            .setContentTitle(if (state.phase == FtpPhase.STARTING) "正在启动 Z8 FTP 收片" else "Z8 FTP 收片")
            .setContentText("${state.host}:${state.port} · 已保存 ${state.count} 个文件")
            .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open).addAction(0, "停止收片", stop).build()
    }

    companion object {
        private const val STOP = "com.liuzh.z8transfer.ftp.STOP"
        private const val CHANNEL = "z8_ftp_receiver"
        private const val NOTIFICATION_ID = 83
        private val mutableStatus = MutableStateFlow(FtpStatus())
        internal val status = mutableStatus.asStateFlow()

        internal fun start(context: Context, host: String, port: Int, password: String, tree: Uri?) {
            val app = context.applicationContext as Z8Application
            if (!app.privacyAccepted || status.value.active) return
            val camera = app.controller.state.value
            if (camera.busy || camera.connected) {
                mutableStatus.value = FtpStatus(error = "请先断开当前相机连接，再启动 FTP 收片")
                return
            }
            mutableStatus.value = FtpStatus(phase = FtpPhase.STARTING, host = host, port = port)
            try {
                val intent = Intent(context, FtpReceiverService::class.java)
                    .putExtra("host", host).putExtra("port", port).putExtra("password", password)
                    .putExtra("directory", tree?.toString())
                ContextCompat.startForegroundService(context, intent)
            } catch (error: Exception) {
                mutableStatus.value = FtpStatus(error = "启动 FTP 失败：${error.localizedMessage}")
            }
        }

        internal fun stop(context: Context) {
            if (!status.value.active || status.value.phase == FtpPhase.STOPPING) return
            context.startService(Intent(context, FtpReceiverService::class.java).setAction(STOP))
        }
    }
}
