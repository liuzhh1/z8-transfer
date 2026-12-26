package com.liuzh.z8transfer.wifi

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.LinkProperties
import com.liuzh.z8transfer.core.WifiEndpoint
import com.liuzh.z8transfer.core.ConnectionAttempt
import com.liuzh.z8transfer.core.sameIpv4Subnet
import java.io.Closeable
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

/** Bind each camera socket to Wi-Fi, even when Android prefers cellular for Internet. */
internal class WifiRoute private constructor(
    private val manager: ConnectivityManager,
    private val network: Network,
    val endpoint: WifiEndpoint,
    private val wifiLock: CameraWifiLock,
) : Closeable {
    private val live = AtomicBoolean(true)
    @Volatile var onLost: (() -> Unit)? = null
    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onLost(lost: Network) {
            if (lost == network) loseRoute()
        }
        override fun onLinkPropertiesChanged(changed: Network, properties: LinkProperties) {
            if (changed != network) return
            // DHCP refresh may publish an empty/IPv6-only snapshot for the same Network.
            // Established sockets, onLost and real protocol I/O remain authoritative then.
            val ipv4 = properties.linkAddresses.filter { it.address is Inet4Address }
            if (ipv4.isNotEmpty() && ipv4.none { link ->
                sameIpv4Subnet(link.address.address,
                    InetAddress.getByName(endpoint.host).address, link.prefixLength)
            }) loseRoute()
        }
    }
    private var registered = false
    private var releaseNetwork: (() -> Unit)? = null
    val available: Boolean get() = live.get()

    private fun loseRoute() {
        if (live.compareAndSet(true, false)) {
            wifiLock.close()
            onLost?.invoke()
        }
    }

    private fun watch() {
        val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        manager.registerNetworkCallback(request, callback)
        registered = true
        check(available && manager.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
            "Wi-Fi 已断开，请在系统 Wi-Fi 设置中重新连接相机"
        }
        wifiLock.acquire()
        if (!available) wifiLock.close()
    }

    fun socket(socket: Socket = Socket(), attempt: ConnectionAttempt? = null): Socket {
        try {
            attempt?.onAbort { socket.close() }
            check(available) { "相机 Wi-Fi 已断开" }
            socket.soTimeout = 30_000
            socket.tcpNoDelay = true
            socket.keepAlive = true
            socket.receiveBufferSize = 4 * 1024 * 1024
            network.bindSocket(socket)
            socket.connect(InetSocketAddress(InetAddress.getByName(endpoint.host), endpoint.port), attempt?.timeoutMs?.toInt() ?: 10_000)
            check(available) { "相机 Wi-Fi 已断开" }
            return socket
        } catch (error: Exception) { runCatching { socket.close() }; throw error }
    }

    override fun close() {
        live.set(false); onLost = null
        wifiLock.close()
        if (registered) { registered = false; runCatching { manager.unregisterNetworkCallback(callback) } }
        val release = releaseNetwork
        releaseNetwork = null
        release?.invoke()
    }

    companion object {
        @Suppress("DEPRECATION")
        fun acquire(context: Context, requested: WifiEndpoint, preferred: Network? = null, releaseNetwork: (() -> Unit)? = null): WifiRoute {
            val manager = context.getSystemService(ConnectivityManager::class.java)
            val networks = (preferred?.let { listOf(it) } ?: manager.allNetworks.toList()).filter {
                manager.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            }.sortedByDescending { it == manager.activeNetwork }
            check(networks.isNotEmpty()) { "尚未连接 Wi-Fi。请先在系统 Wi-Fi 设置中连接 Z8 显示的热点，并选择保持连接" }
            for (network in networks) {
                val properties = manager.getLinkProperties(network) ?: continue
                val address = if (requested.host.isNotBlank()) requested.host else
                    properties.routes.firstNotNullOfOrNull { route ->
                        (route.gateway as? Inet4Address)?.hostAddress?.takeIf { WifiEndpoint.isLocalIpv4(it) }
                    } ?: "192.168.1.1"
                val target = InetAddress.getByName(address)
                // Require a directly attached subnet; a router default route is insufficient.
                if (properties.linkAddresses.none { link ->
                    link.address is Inet4Address && sameIpv4Subnet(link.address.address, target.address, link.prefixLength)
                }) continue
                val route = WifiRoute(manager, network, WifiEndpoint(address, requested.port), CameraWifiLock(context))
                route.releaseNetwork = releaseNetwork
                try { route.watch(); return route } catch (error: Exception) { route.close(); throw error }
            }
            error("当前 Wi-Fi 无法直达相机地址。请连接 Z8 热点；若地址不同，可在高级设置中填写相机 IPv4")
        }
    }
}
