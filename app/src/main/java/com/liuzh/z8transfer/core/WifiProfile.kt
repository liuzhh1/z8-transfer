package com.liuzh.z8transfer.core

enum class WifiSecurity(val label: String) { WPA2("WPA2 / 兼容模式"), WPA3("WPA3"), OPEN("开放网络") }

data class WifiProfile(val ssid: String, val password: String, val endpoint: WifiEndpoint = WifiEndpoint(),
    val security: WifiSecurity = WifiSecurity.WPA2, val autoConnect: Boolean = true) {
    init {
        require(ssid.isNotBlank() && ssid.toByteArray(Charsets.UTF_8).size <= 32) { "热点名称应为 1–32 字节" }
        require(security == WifiSecurity.OPEN || password.length in 8..63 && password.all { it in ' '..'~' }) {
            "热点密码需要 8–63 位英文字母、数字或符号"
        }
    }

    override fun toString() = "WifiProfile(ssid=$ssid, security=$security, autoConnect=$autoConnect)"
}
