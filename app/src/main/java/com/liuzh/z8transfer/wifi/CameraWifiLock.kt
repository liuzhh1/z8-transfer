package com.liuzh.z8transfer.wifi

import android.content.Context
import android.net.wifi.WifiManager
import java.io.Closeable

/** Owned by an active camera session or FTP listener and released with that owner. */
internal class CameraWifiLock(context: Context) : Closeable {
    @Suppress("DEPRECATION")
    private val lock = context.applicationContext.getSystemService(WifiManager::class.java)
        .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "Z8Transfer:Camera").apply {
            setReferenceCounted(false)
        }

    @Synchronized fun acquire() { if (!lock.isHeld) lock.acquire() }
    @Synchronized override fun close() { if (lock.isHeld) lock.release() }
}
