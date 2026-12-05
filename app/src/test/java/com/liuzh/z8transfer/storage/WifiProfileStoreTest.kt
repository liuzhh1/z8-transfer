package com.liuzh.z8transfer.storage

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.liuzh.z8transfer.core.WifiEndpoint
import com.liuzh.z8transfer.core.WifiProfile
import com.liuzh.z8transfer.core.WifiSecurity
import org.junit.Assert.*
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WifiProfileStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val store = WifiProfileStore(context) { key }
    private val profile = WifiProfile("Nikon_Z8_TEST", "camera-test-123", WifiEndpoint("192.168.1.1"), autoConnect = true)

    @After fun clear() { store.clear() }

    @Test fun credentialsRoundTripEncryptedAndCanBeForgotten() {
        store.save(profile)
        assertEquals(profile, WifiProfileStore(context) { key }.read())
        val stored = context.getSharedPreferences("saved-camera-wifi", Context.MODE_PRIVATE).getString("profile", "").orEmpty()
        assertFalse(stored.contains(profile.password))
        assertFalse(stored.contains(profile.ssid))
        assertFalse(profile.toString().contains(profile.password))
        store.clear()
        assertNull(store.read())
    }

    @Test fun changedCiphertextIsRejected() {
        store.save(profile)
        val preferences = context.getSharedPreferences("saved-camera-wifi", Context.MODE_PRIVATE)
        val value = preferences.getString("profile", null)!!
        val parts = value.split('.')
        val bytes = android.util.Base64.decode(parts[1], android.util.Base64.NO_WRAP)
        bytes[0] = (bytes[0].toInt() xor 1).toByte()
        preferences.edit().putString("profile", parts[0] + "." + android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)).commit()
        assertThrows(Exception::class.java) { store.read() }
    }

    @Test fun invalidHotspotCredentialsAreRejectedBeforeRequestingNetwork() {
        assertThrows(IllegalArgumentException::class.java) { profile.copy(ssid = "") }
        assertThrows(IllegalArgumentException::class.java) { profile.copy(password = "short") }
        assertThrows(IllegalArgumentException::class.java) { profile.copy(ssid = "相".repeat(11)) }
        assertEquals("", WifiProfile("open-camera", "", security = WifiSecurity.OPEN).password)
    }
}
