package com.liuzh.z8transfer.wifi

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.LinkProperties
import android.net.wifi.WifiNetworkSpecifier
import com.liuzh.z8transfer.core.ConnectionAttempt
import com.liuzh.z8transfer.core.WifiProfile
import com.liuzh.z8transfer.core.WifiSecurity
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.Closeable
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal class SavedWifiNetwork private constructor(private val manager: ConnectivityManager) : Closeable {
    private val closed = AtomicBoolean(false)
    private var callback: ConnectivityManager.NetworkCallback? = null
    lateinit var network: Network
        private set

    override fun close() {
        if (closed.compareAndSet(false, true)) callback?.let { runCatching { manager.unregisterNetworkCallback(it) } }
    }

    companion object {
        suspend fun join(context: Context, profile: WifiProfile, attempt: ConnectionAttempt): SavedWifiNetwork =
            withTimeoutOrNull(attempt.timeoutMs) { suspendCancellableCoroutine<SavedWifiNetwork> { result ->
                val manager = context.getSystemService(ConnectivityManager::class.java)
                val lease = SavedWifiNetwork(manager)
                val specifier = WifiNetworkSpecifier.Builder().setSsid(profile.ssid).apply {
                    when (profile.security) {
                        WifiSecurity.WPA2 -> setWpa2Passphrase(profile.password)
                        WifiSecurity.WPA3 -> setWpa3Passphrase(profile.password)
                        WifiSecurity.OPEN -> Unit
                    }
                }.build()
                val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).setNetworkSpecifier(specifier).build()
                val callback = object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        lease.network = network
                    }
                    override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) {
                        if (!lease.closed.get() && result.isActive && properties.linkAddresses.any { it.address is java.net.Inet4Address }) {
                            lease.network = network
                            result.resume(lease)
                        }
                    }
                    override fun onLost(network: Network) {
                        if (result.isActive) {
                            lease.close()
                            result.resumeWithException(IOException("相机热点已断开，请打开相机 Wi-Fi 后重试"))
                        }
                    }
                    override fun onUnavailable() {
                        lease.close()
                        if (result.isActive) result.resumeWithException(com.liuzh.z8transfer.core.DoNotRetryConnection("系统未同意或找不到相机热点，本次不会重复弹窗。请检查热点名称和密码后手动连接。"))
                    }
                }
                lease.callback = callback
                result.invokeOnCancellation { lease.close() }
                try {
                    attempt.onAbort(lease::close)
                    manager.requestNetwork(request, callback, attempt.timeoutMs.toInt())
                    if (lease.closed.get()) runCatching { manager.unregisterNetworkCallback(callback) }
                } catch (error: Exception) {
                    lease.close()
                    if (result.isActive) result.resumeWithException(error)
                }
            } } ?: throw IOException("连接相机热点超时，请确认热点开启、允许系统连接提示后重试")
    }
}
