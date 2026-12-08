package com.liuzh.z8transfer

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.liuzh.z8transfer.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ParameterWriteControllerTest {
    private lateinit var controller: AppController
    private lateinit var source: Source

    @Before fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val context: Context = ApplicationProvider.getApplicationContext()
        controller = AppController(context)
        source = Source()
    }

    @After fun cleanup() = runBlocking {
        controller.scope.coroutineContext[Job]?.cancelAndJoin()
        Dispatchers.resetMain()
    }

    private suspend fun await(predicate: (AppState) -> Boolean) =
        withTimeout(5000) { controller.state.first(predicate) }

    private suspend fun open() {
        val opener: suspend (ConnectionAttempt) -> CameraTransport = { source }
        controller.javaClass.declaredMethods.single { it.name == "connectCamera" }
            .apply { isAccessible = true }.invoke(controller, opener)
        await { it.connected && !it.connecting }
        controller.openRemote()
        await { it.remote.status.parametersLoaded && !it.remote.busy }
    }

    private fun setIso(value: Long) = controller.remoteAction(RemoteAction.SetParameter(ShootingSetting.ISO, value))
    private suspend fun nextWrite() = withTimeout(5000) { source.calls.receive() }
    private fun confirmedIso() = controller.state.value.remote.status.parameters.single().property!!.current

    @Test fun latestValueDrainsOnlyAfterReadbackAndOtherActionsAreNotReplayed() = runBlocking {
        open()
        setIso(100)
        val first = nextWrite()
        setIso(200)
        setIso(400)
        controller.remoteAction(RemoteAction.Capture(false))
        controller.remoteAction(RemoteAction.Focus)
        assertEquals(listOf(100L), source.writes.toList())
        assertEquals(50L, confirmedIso())
        assertTrue(controller.state.value.remote.pending)
        first.result.complete(100)
        val latest = nextWrite()
        assertEquals(400L, latest.value)
        assertEquals(100L, confirmedIso())
        assertTrue(controller.state.value.remote.pending)
        latest.result.complete(400)
        await { !it.remote.busy }
        assertEquals(400L, confirmedIso())
        assertEquals(listOf(100L, 400L), source.writes.toList())
        assertEquals(0, source.captures.get())
        assertEquals(0, source.focuses.get())
    }

    @Test fun failedWriteClearsBurstAndKeepsAuthoritativeValueUntilExplicitNewInput() = runBlocking {
        open()
        setIso(100)
        val first = nextWrite()
        setIso(200)
        setIso(400)
        first.result.completeExceptionally(IOException("write failed"))
        await { it.remote.status.error == "write failed" && !it.remote.busy }
        assertFalse(controller.state.value.remote.pending)
        assertEquals(50L, confirmedIso())
        assertEquals(listOf(100L), source.writes.toList())
        setIso(800)
        val fresh = nextWrite()
        assertEquals(800L, fresh.value)
        fresh.result.complete(800)
        await { !it.remote.busy }
        assertEquals(listOf(100L, 800L), source.writes.toList())
    }

    @Test fun closingInflightWriteDiscardsQueuedValuesBeforeNextSession() = runBlocking {
        open()
        setIso(100)
        val first = nextWrite()
        setIso(400)
        controller.closeRemote()
        await { !it.remote.open }
        first.result.complete(100)
        controller.openRemote()
        await { it.remote.status.parametersLoaded && !it.remote.busy }
        assertEquals(listOf(100L), source.writes.toList())
        setIso(800)
        val fresh = nextWrite()
        assertEquals(800L, fresh.value)
        fresh.result.complete(800)
        await { !it.remote.busy }
        assertEquals(listOf(100L, 800L), source.writes.toList())
    }

    private data class Write(val value: Long, val result: CompletableDeferred<Long> = CompletableDeferred())

    private class Source : CameraTransport {
        override val sessionId = "parameter-controller-session"
        override val displayName = "Test camera"
        override val diagnostics = "test"
        override var attached = true
        val writes = CopyOnWriteArrayList<Long>()
        val calls = Channel<Write>(Channel.UNLIMITED)
        val captures = AtomicInteger()
        val focuses = AtomicInteger()
        private fun parameters(value: Long) = listOf(ShootingParameter(ShootingSetting.ISO,
            DeviceProperty(0x500f, 4, true, value, listOf(50, 100, 200, 400, 800))))
        override val remoteControl = object : RemoteCamera {
            override val capabilities = RemoteCapabilities(capture = true, autofocus = true, parameters = true)
            override suspend fun readParameters() = parameters(50)
            override suspend fun setParameter(setting: ShootingSetting, value: Long): List<ShootingParameter> {
                writes += value
                val call = Write(value)
                calls.send(call)
                return parameters(call.result.await())
            }
            override suspend fun startLiveView() = Unit
            override suspend fun stopLiveView() = Unit
            override suspend fun frame(): ByteArray? = null
            override suspend fun focus() { focuses.incrementAndGet() }
            override suspend fun capture(autofocus: Boolean, onAccepted: () -> Unit): CaptureReceipt {
                captures.incrementAndGet()
                onAccepted()
                return CaptureReceipt(true, "saved")
            }
            override suspend fun close() = Unit
        }
        override suspend fun scan(onBatch: (List<CameraPhoto>) -> Unit, onExamined: (Int) -> Unit) = Unit
        override suspend fun thumbnail(photo: CameraPhoto): ByteArray? = null
        override suspend fun copyOriginal(photo: CameraPhoto, destination: OriginalDestination, progress: (Long) -> Unit) = Unit
        override fun markDetached() { attached = false }
        override suspend fun close() { attached = false }
    }
}
