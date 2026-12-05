package com.liuzh.z8transfer.wifi

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkAddress
import android.net.LinkProperties
import androidx.test.core.app.ApplicationProvider
import com.liuzh.z8transfer.core.ConnectionAttempt
import com.liuzh.z8transfer.core.WifiProfile
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import java.net.InetAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SavedWifiNetworkTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(ConnectivityManager::class.java)
    private val shadow = shadowOf(manager)
    private val profile = WifiProfile("Nikon_Z8_TEST", "camera-test-123")

    @Test fun connectionWaitsForIpv4AndRetainsRequestUntilSessionCloses() = runBlocking {
        val attempt = ConnectionAttempt()
        val pending = async(start = CoroutineStart.UNDISPATCHED) { SavedWifiNetwork.join(context, profile, attempt) }
        val callback = shadow.networkCallbacks.single()
        val network = ShadowNetwork.newInstance(521)
        callback.onAvailable(network)
        assertFalse(pending.isCompleted)
        val links = LinkProperties().apply {
            setLinkAddresses(listOf(ReflectionHelpers.callConstructor(LinkAddress::class.java,
                ClassParameter.from(InetAddress::class.java, InetAddress.getByName("192.168.1.20")),
                ClassParameter.from(Int::class.javaPrimitiveType!!, 24))))
        }
        callback.onLinkPropertiesChanged(network, links)
        val lease = withTimeout(1000) { pending.await() }
        attempt.complete()
        assertEquals(network, lease.network)
        assertEquals(1, shadow.networkCallbacks.size)
        lease.close(); lease.close()
        assertTrue(shadow.networkCallbacks.isEmpty())
    }

    @Test fun cancellationUnregistersThePendingNetworkRequest() = runBlocking {
        val attempt = ConnectionAttempt()
        val pending = async(start = CoroutineStart.UNDISPATCHED) { SavedWifiNetwork.join(context, profile, attempt) }
        assertEquals(1, shadow.networkCallbacks.size)
        pending.cancelAndJoin()
        attempt.cancel()
        assertTrue(shadow.networkCallbacks.isEmpty())
    }

    @Test fun unavailableNetworkReleasesRequestAndReportsFailure() = runBlocking {
        supervisorScope {
            val pending = async(start = CoroutineStart.UNDISPATCHED) { SavedWifiNetwork.join(context, profile, ConnectionAttempt()) }
            shadow.networkCallbacks.single().onUnavailable()
            assertTrue(runCatching { pending.await() }.exceptionOrNull()?.message.orEmpty().contains("热点"))
            assertTrue(shadow.networkCallbacks.isEmpty())
        }
    }

    @Test fun losingTheNetworkBeforeIpv4ReleasesTheRequest() = runBlocking {
        supervisorScope {
            val pending = async(start = CoroutineStart.UNDISPATCHED) { SavedWifiNetwork.join(context, profile, ConnectionAttempt()) }
            val callback = shadow.networkCallbacks.single()
            val network = ShadowNetwork.newInstance(522)
            callback.onAvailable(network)
            callback.onLost(network)
            assertTrue(runCatching { pending.await() }.exceptionOrNull()?.message.orEmpty().contains("热点已断开"))
            assertTrue(shadow.networkCallbacks.isEmpty())
        }
    }
}
