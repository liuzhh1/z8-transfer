package com.liuzh.z8transfer.storage

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.liuzh.z8transfer.core.WifiEndpoint
import com.liuzh.z8transfer.core.WifiProfile
import com.liuzh.z8transfer.core.WifiSecurity
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class WifiProfileStore(context: Context, private val key: () -> SecretKey = ::profileKey) {
    private val preferences = context.getSharedPreferences("saved-camera-wifi", Context.MODE_PRIVATE)

    fun read(): WifiProfile? {
        val stored = preferences.getString("profile", null) ?: return null
        val parts = stored.split('.')
        check(parts.size == 2) { "已保存的 Wi-Fi 配置格式无效" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)))
        val data = JSONObject(String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8))
        return WifiProfile(data.getString("ssid"), data.getString("password"),
            WifiEndpoint(data.getString("host"), data.getInt("port")),
            WifiSecurity.valueOf(data.getString("security")), data.getBoolean("autoConnect"))
    }

    @Suppress("ApplySharedPref", "UseKtx")
    fun save(profile: WifiProfile) {
        val data = JSONObject().put("ssid", profile.ssid).put("password", profile.password)
            .put("host", profile.endpoint.host).put("port", profile.endpoint.port)
            .put("security", profile.security.name).put("autoConnect", profile.autoConnect)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(data.toString().toByteArray(Charsets.UTF_8))
        val stored = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + "." + Base64.encodeToString(encrypted, Base64.NO_WRAP)
        check(preferences.edit().putString("profile", stored).commit()) { "无法保存 Wi-Fi 配置，请检查手机空间" }
    }

    @Suppress("ApplySharedPref", "UseKtx")
    fun clear() { check(preferences.edit().remove("profile").commit()) { "无法删除已保存的配置" } }
}

private fun profileKey(): SecretKey {
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (store.getKey("z8-wifi-profile", null) as? SecretKey)?.let { return it }
    return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
        init(KeyGenParameterSpec.Builder("z8-wifi-profile", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
    }.generateKey()
}
