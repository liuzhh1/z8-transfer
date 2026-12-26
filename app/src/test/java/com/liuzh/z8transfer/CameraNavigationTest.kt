package com.liuzh.z8transfer

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.liuzh.z8transfer.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Assert.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

/** Exercise the real controller's connection/navigation path with a camera whose scan can remain unfinished. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class CameraNavigationTest {
    private lateinit var controller: AppController
    private lateinit var source: Source
    @Before fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val context: Context = ApplicationProvider.getApplicationContext()
        controller = AppController(context)
        source = Source()
    }
    @After fun cleanup() = runBlocking {
        if (::controller.isInitialized) controller.scope.coroutineContext[Job]?.cancelAndJoin()
        Dispatchers.resetMain()
    }
    private fun connect(open: suspend (ConnectionAttempt) -> CameraTransport = { source }) {
        controller.javaClass.declaredMethods.single { it.name == "connectCamera" }.apply { isAccessible = true }
            .invoke(controller,open)
    }
    private suspend fun await(predicate: (AppState) -> Boolean): AppState = try {
        withTimeout(5000) { controller.state.first(predicate) }
    } catch (error: TimeoutCancellationException) {
        throw AssertionError("Controller did not reach the expected state: ${controller.state.value}", error)
    }
    @Test fun liveFrameRotationAndPointMetadataStayTogetherThroughController() = runBlocking {
        val bitmap = android.graphics.Bitmap.createBitmap(600,400,android.graphics.Bitmap.Config.ARGB_8888)
        source.frameBytes = java.io.ByteArrayOutputStream().also {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,90,it)
        }.toByteArray()
        val geometry = LiveViewGeometry(600,400,6000,4000,3000,2000,3000,2000,90)
        source.frameInfo = LiveViewInfo(geometry)
        connect(); await { it.connected }; controller.openRemote()
        val state = await { it.remote.frame != null && !it.remote.busy }
        assertEquals(400,state.remote.frame!!.width); assertEquals(600,state.remote.frame!!.height)
        assertEquals(geometry,state.remote.liveViewInfo!!.geometry)
        assertEquals(1,source.parameterReads.get())
        assertEquals(100L,state.remote.status.quickParameters.single().property!!.current)
        controller.remoteAction(RemoteAction.FocusAt(FocusPoint(.25f,.25f),geometry,false))
        await { it.remote.status.focusRequest?.phase == FocusRequestPhase.ACCEPTED && !it.remote.busy }
        assertEquals(listOf(FocusPoint(.25f,.25f)),source.pointCalls)
        assertEquals(0,source.captures.get()); assertEquals(0,source.scans.get())
    }
    private fun provideRemoteFrames() {
        val image=android.graphics.Bitmap.createBitmap(60,40,android.graphics.Bitmap.Config.ARGB_8888)
        source.frameBytes=java.io.ByteArrayOutputStream().also {
            image.compress(android.graphics.Bitmap.CompressFormat.JPEG,90,it)
        }.toByteArray()
        source.frameInfo=LiveViewInfo(LiveViewGeometry(60,40,6000,4000,6000,4000,3000,2000))
    }
    @Test fun firstImageAppearsBeforeAutomaticParametersFinishAndTheyLoadOnlyOnce() = runBlocking {
        provideRemoteFrames(); val barrier=CompletableDeferred<Unit>(); source.parameterBarrier=barrier
        connect(); await { it.connected }; controller.openRemote()
        val first=await { it.remote.frame != null && source.parameterReads.get()==1 }
        assertTrue(first.remote.busy); assertTrue(first.remote.status.quickParameters.isEmpty())
        barrier.complete(Unit)
        await { it.remote.status.quickParameters.isNotEmpty() && !it.remote.busy && it.remote.frameNumber>=3 }
        assertEquals(1,source.parameterReads.get()); assertEquals(0,source.scans.get())
    }
    @Test fun initialParameterFailureKeepsVideoRunningAndRequiresExplicitRetry() = runBlocking {
        provideRemoteFrames(); source.parameterError=java.io.IOException("parameters unavailable")
        connect(); await { it.connected }; controller.openRemote()
        await { it.remote.status.error=="parameters unavailable" && !it.remote.busy && it.remote.frameNumber>=3 }
        assertEquals(1,source.parameterReads.get()); assertTrue(controller.state.value.remote.status.live)
        source.parameterError=null
        controller.remoteAction(RemoteAction.ReadParameters)
        await { it.remote.status.parametersLoaded && !it.remote.busy }
        assertEquals(2,source.parameterReads.get()); assertEquals(0,source.scans.get())
    }
    @Test fun captureOnlySessionAlsoLoadsInitialParametersWithoutWaitingForAFrame() = runBlocking {
        source.remoteLiveView=false
        connect(); await { it.connected }; controller.openRemote()
        await { it.remote.status.parametersLoaded && !it.remote.busy }
        assertEquals(1,source.parameterReads.get()); assertEquals(0,source.starts.get())
    }
    @Test fun pointFeedbackIsPublishedImmediatelyWhileCameraIsStillProcessing() = runBlocking {
        provideRemoteFrames(); val barrier=CompletableDeferred<Unit>(); source.pointBarrier=barrier
        connect(); await { it.connected }; controller.openRemote()
        val ready=await { it.remote.frame != null && it.remote.status.parametersLoaded && !it.remote.busy }
        val action=RemoteAction.FocusAt(FocusPoint(.4f,.6f),checkNotNull(ready.remote.liveViewInfo).geometry,false)
        controller.remoteAction(action)
        assertEquals(FocusRequestPhase.SENDING,controller.state.value.remote.status.focusRequest?.phase)
        assertTrue(controller.state.value.remote.busy)
        controller.remoteAction(action)
        barrier.complete(Unit)
        await { it.remote.status.focusRequest?.phase==FocusRequestPhase.ACCEPTED && !it.remote.busy }
        assertEquals(1,source.pointCalls.size); assertEquals(0,source.captures.get())
    }
    @Test fun cancellingConnectionReleasesResourcesAndDoesNotPublishLateSuccess() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val released = CompletableDeferred<Unit>()
        val aborts = AtomicInteger()
        val original = source
        var attempts = 0
        connect { attempt ->
            if (++attempts == 1) withContext(Dispatchers.IO + NonCancellable) {
                attempt.onAbort { aborts.incrementAndGet(); original.markDetached(); released.complete(Unit) }
                started.complete(Unit)
                released.await()
                original
            } else source
        }
        withTimeout(5000) { started.await() }
        controller.cancelConnection()
        controller.cancelConnection()
        await { !it.connecting }
        assertFalse(controller.state.value.connected)
        assertFalse(controller.state.value.cancellingConnection)
        assertNull(controller.state.value.error)
        assertEquals(1, aborts.get())
        assertFalse(original.attached)
        source = Source()
        controller.reconnect()
        await { it.connected && !it.connecting }
        assertEquals(2, attempts)
        assertEquals(0, source.scans.get())
    }

    @Test fun backgroundPauseRequiresExplicitResumeAndClearsAfterResume() = runBlocking {
        connect(); await { it.connected }
        controller.openRemote(); await { it.remote.status.live && !it.remote.busy }
        controller.setForeground(false)
        await { !it.remote.open }
        assertTrue(controller.state.value.remotePaused)
        controller.setForeground(true)
        assertFalse(controller.state.value.remote.open)
        assertEquals(1, source.starts.get())
        controller.openRemote(); await { it.remote.status.live && !it.remote.busy }
        assertFalse(controller.state.value.remotePaused)
        assertEquals(2, source.starts.get())
    }

    @Test fun requestedWifiRemoteStartsAfterSystemConfirmationReturnsToForeground() = runBlocking {
        controller.setForeground(false)
        controller.selectPage(CameraPage.REMOTE)
        connect {
            controller.javaClass.getDeclaredField("startPageAfterWifi").apply { isAccessible = true }.setBoolean(controller, true)
            source
        }
        await { it.connected && !it.connecting }
        assertFalse(controller.state.value.remote.open)
        controller.setForeground(true)
        await { it.remote.status.live && !it.remote.busy }
        assertEquals(1, source.starts.get())
        controller.setForeground(false)
        await { !it.remote.open }
        controller.setForeground(true)
        assertFalse(controller.state.value.remote.open)
    }

    @Test fun cancellingSavedWifiPausesAutomaticConnectionAndReleasesTheRequest() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val networks = org.robolectric.Shadows.shadowOf(context.getSystemService(android.net.ConnectivityManager::class.java))
        controller.connectWifiProfile(WifiProfile("Nikon_Z8_TEST", "camera-test-123"))
        assertEquals(1, networks.networkCallbacks.size)
        controller.cancelConnection()
        await { !it.connecting }
        assertTrue(controller.state.value.autoConnectPaused)
        assertTrue(networks.networkCallbacks.isEmpty())
        controller.setForeground(true)
        assertFalse(controller.state.value.connected)
    }

    @Test fun duplicateConnectCannotReplaceAnAttachedSession() = runBlocking {
        val opened = AtomicInteger()
        connect { opened.incrementAndGet(); source }; await { it.connected && !it.connecting }
        connect { opened.incrementAndGet(); Source() }
        assertEquals(1, opened.get()); assertEquals(0, source.closes.get())
        assertTrue(source.attached); assertTrue(controller.state.value.connected)
    }

    @Test fun navigatingWhileHandshakePendingUsesOneSessionAndLatestDestination() = runBlocking {
        val gate = CompletableDeferred<Unit>(); val opens = AtomicInteger(); val aborts = AtomicInteger()
        connect { attempt -> opens.incrementAndGet(); attempt.onAbort { aborts.incrementAndGet() }; gate.await(); source }
        await { it.connecting }
        controller.selectPage(CameraPage.PHOTOS)
        await { it.page == CameraPage.PHOTOS && !it.switchingPage }
        controller.selectPage(CameraPage.REMOTE)
        await { it.page == CameraPage.REMOTE && !it.switchingPage }
        assertTrue(controller.state.value.connecting); assertFalse(controller.state.value.autoConnectPaused)
        gate.complete(Unit)
        await { it.connected && it.remote.status.live }
        assertEquals(1, opens.get()); assertEquals(0, aborts.get()); assertEquals(0, source.scans.get())
    }

    @Test fun tenRoundTripsReadPhotosAndLiveViewWithoutAnotherHandshake() = runBlocking {
        provideRemoteFrames()
        val opened = AtomicInteger()
        connect { opened.incrementAndGet(); source }; await { it.connected }
        repeat(10) {
            controller.openRemote()
            await { it.remote.frame != null && !it.remote.busy }
            controller.selectPage(CameraPage.PHOTOS)
            val album = await { it.photosCurrent && !it.switchingPage && !it.remote.open }
            assertEquals(source.files.single().key, album.photos.single().key)
            controller.selectPage(CameraPage.HOME); await { !it.switchingPage && it.page == CameraPage.HOME }
        }
        assertEquals(1, opened.get()); assertEquals(0, source.closes.get()); assertEquals(10, source.starts.get())
        assertEquals(10, source.scans.get()); assertEquals(0, source.captures.get())
    }

    @Test fun cameraBusyOnExitKeepsSessionAndCanRetryReleaseWithoutReplayingShutter() = runBlocking {
        var opens = 0
        connect { opens++; source }; await { it.connected }
        controller.openRemote(); await { it.remote.status.live && !it.remote.busy }
        source.cleanupFailure = RemoteCommandRejected(0x2019, "结束实时取景")
        controller.selectPage(CameraPage.PHOTOS)
        val after = await { it.photosCurrent && it.remoteCleanupWarning != null && !it.switchingPage }
        assertTrue(after.connected); assertTrue(source.attached); assertEquals(1, after.photos.size)
        assertEquals(0, source.closes.get()); assertEquals(1, opens)
        controller.openRemote(); await { !it.switchingPage && it.page == CameraPage.REMOTE }
        assertFalse(controller.state.value.remote.open)
        source.cleanupFailure = null
        controller.retryRemoteCleanup(); await { it.remoteCleanupWarning == null && it.remote.status.live }
        assertEquals(1, opens); assertEquals(0, source.captures.get())
    }

    @Test fun invalidPtpSessionDoesNotShowAsConnected() = runBlocking {
        connect(); await { it.connected }; controller.openRemote(); await { it.remote.status.live }
        source.cleanupFailure = RemoteCommandRejected(0x2003, "关闭取景")
        controller.selectPage(CameraPage.HOME)
        val lost = await { !it.connected && it.error != null && !it.switchingPage }
        assertFalse(source.attached); assertNull(lost.remoteCleanupWarning)
    }

    @Test fun explicitDisconnectInRemoteActuallyEndsTransportAndSuppressesRecovery() = runBlocking {
        connect(); await { it.connected }; controller.openRemote(); await { it.remote.status.live }
        controller.disconnect()
        val stopped = await { !it.connected && !it.remote.open }
        assertTrue(stopped.autoConnectPaused); assertFalse(source.attached)
        controller.setForeground(false); controller.setForeground(true)
        assertFalse(controller.state.value.connected)
    }

    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun returningToAPreviewReusesTheDecodedImage() = runBlocking {
        val bitmap = android.graphics.Bitmap.createBitmap(80, 60, android.graphics.Bitmap.Config.ARGB_8888)
        val output = java.io.ByteArrayOutputStream()
        bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, output)
        val bytes = output.toByteArray()
        source.originalBytes = bytes
        source.files = listOf(Source.photo(1).copy(size = bytes.size.toLong()))
        connect(); await { it.connected && !it.connecting }
        controller.selectPage(CameraPage.PHOTOS); await { it.photosCurrent }
        val file = source.files.single()
        val first = controller.preview(file)
        val second = controller.preview(file)
        assertNotNull(first)
        assertSame(first, second)
        assertEquals(1, source.copies.get())
    }
    @Test fun failedConnectionCanBeRetriedWithoutDuplicateHandshakes() = runBlocking {
        var attempts = 0
        connect {
            attempts++
            if (attempts == 1) error("temporary connection failure")
            source
        }
        await { !it.connecting && it.error != null }
        assertTrue(controller.state.value.canReconnect)
        controller.reconnect()
        await { it.connected }
        controller.reconnect()
        assertEquals(2, attempts)
        assertNull(controller.state.value.error)
        assertEquals(0, source.scans.get())
    }

    @Test fun explicitReconnectUsesNewSessionAndSelectedPage() = runBlocking {
        connect(); await { it.connected }
        controller.selectPage(CameraPage.PHOTOS); await { it.photosCurrent }
        controller.toggle(source.files.single())
        controller.disconnect()
        assertTrue(controller.state.value.selected.isEmpty())
        source = Source()
        controller.reconnect()
        await { it.connected && it.photosCurrent }
        assertEquals(1, source.scans.get())
        assertTrue(controller.state.value.selected.isEmpty())
    }
    private class Source : CameraTransport {
        override val sessionId = "navigation-session"
        override val displayName = "Nikon Z8"
        override val diagnostics = "test camera"
        override var attached = true
        private val wire = Mutex()
        val scans = AtomicInteger(); val cancelledScans = AtomicInteger(); val starts = AtomicInteger(); val captures = AtomicInteger()
        var slowScan = false
        var publishBeforeWait = false
        var failScan = false
        @Volatile var scanning = false
        var files = listOf(photo(1))
        val closes = AtomicInteger()
        var closeBarrier: CompletableDeferred<Unit>? = null
        var originalBytes: ByteArray? = null
        val copies = AtomicInteger()
        val parameterReads = java.util.concurrent.atomic.AtomicInteger()
        val parameterWrites = java.util.concurrent.atomic.AtomicInteger()
        var parameterBarrier: CompletableDeferred<Unit>? = null
        var parameterError: Exception? = null
        var pointBarrier: CompletableDeferred<Unit>? = null
        var cleanupFailure: Exception? = null
        var remoteLiveView = true
        var frameBytes: ByteArray? = null
        var frameInfo: LiveViewInfo? = null
        val pointCalls = mutableListOf<FocusPoint>()
        override val remoteControl = object : RemoteCamera {
            override val capabilities get() = RemoteCapabilities(remoteLiveView,true,true,true,true)
            override val liveViewInfo: LiveViewInfo? get() = frameInfo
            override suspend fun readParameters(): List<ShootingParameter> {
                parameterReads.incrementAndGet()
                parameterBarrier?.await(); parameterError?.let { throw it }
                return listOf(ShootingParameter(ShootingSetting.ISO,DeviceProperty(0x500f,4,true,100,listOf(100,200))))
            }
            override suspend fun setParameter(setting: ShootingSetting, value: Long): List<ShootingParameter> {
                parameterWrites.incrementAndGet()
                return listOf(ShootingParameter(setting,DeviceProperty(0x500f,4,true,value,listOf(100,200))))
            }
            override suspend fun startLiveView() = wire.withLock { check(!scanning); starts.incrementAndGet(); Unit }
            override suspend fun stopLiveView() = Unit
            override suspend fun frame(): ByteArray? = frameBytes
            override suspend fun focus() = Unit
            override suspend fun focusAt(point: FocusPoint,geometry: LiveViewGeometry,autofocus: Boolean) {
                check(geometry == frameInfo?.geometry); pointCalls += point
                pointBarrier?.await()
            }
            override suspend fun capture(autofocus: Boolean, onAccepted: () -> Unit): CaptureReceipt {
                check(!scanning); captures.incrementAndGet(); files = files + photo(2); onAccepted()
                return CaptureReceipt(true,"saved")
            }
            override suspend fun close() { cleanupFailure?.let { throw it } }
        }
        override suspend fun scan(onBatch: (List<CameraPhoto>) -> Unit, onExamined: (Int) -> Unit) = wire.withLock {
            scans.incrementAndGet(); scanning = true
            try {
                if (failScan) error("card scan unavailable")
                if (slowScan) {
                    if (publishBeforeWait) { onBatch(files); onExamined(files.size) }
                    awaitCancellation()
                }
                onBatch(files); onExamined(files.size)
            } finally {
                scanning = false
                if (slowScan) {
                    cancelledScans.incrementAndGet()
                    // A late callback from a cancelled scan must not leak into the remote page.
                    onBatch(listOf(photo(99))); onExamined(999)
                }
            }
        }
        override suspend fun thumbnail(photo: CameraPhoto): ByteArray? = null
        override suspend fun copyOriginal(photo: CameraPhoto, destination: OriginalDestination, progress: (Long) -> Unit) {
            val data = originalBytes ?: return
            copies.incrementAndGet()
            java.io.FileOutputStream(destination.fileDescriptor).apply { write(data); flush() }
            progress(data.size.toLong())
        }
        override fun markDetached() { attached = false }
        override suspend fun close() {
            closes.incrementAndGet()
            closeBarrier?.await()
            attached = false
        }
        companion object {
            fun photo(i: Int) = CameraPhoto("navigation-session","camera",1,"card","CF",i,"DCIM/100",
                "DSC_$i.JPG",100,1000,1000,PhotoKind.JPEG)
        }
    }
    @Test fun connectionDoesNotLoadAnyPhotoUntilDownloadsIsSelected() = runBlocking {
        connect(); await { it.connected }
        assertEquals(CameraPage.HOME,controller.state.value.page)
        assertEquals(0,source.scans.get()); assertFalse(controller.state.value.photosCurrent)
        controller.selectPage(CameraPage.PHOTOS)
        await { it.photosCurrent }
        assertEquals(1,source.scans.get()); assertEquals(1,controller.state.value.photos.size)
    }

    @Test fun dateAndFormatAreAppliedDuringLoadingAndCanBeChanged() = runBlocking {
        val time = java.time.LocalDate.now().atTime(12,0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val jpeg = Source.photo(1).copy(takenAt = time)
        val raw = Source.photo(2).copy(takenAt = time, name = "DSC_2.NEF", kind = PhotoKind.RAW)
        val old = Source.photo(3).copy(takenAt = time - 48 * 60 * 60 * 1000L)
        source.files = listOf(jpeg, raw, old)
        connect(); await { it.connected }
        controller.loadPhotos(PhotoLoadOptions(PhotoLoadPeriod.TODAY, PhotoLoadKind.JPEG))
        await { it.photosCurrent }
        assertEquals(listOf(jpeg), controller.state.value.photos)
        controller.loadPhotos(PhotoLoadOptions(PhotoLoadPeriod.TODAY, PhotoLoadKind.RAW))
        await { it.photosCurrent }
        assertEquals(listOf(raw), controller.state.value.photos)
        controller.loadPhotos(PhotoLoadOptions())
        await { it.photosCurrent }
        assertEquals(3, controller.state.value.photos.size)
        assertEquals(3, source.scans.get())
    }

    @Test fun publishedFilesCanBeDownloadedWithoutWaitingForTheRestOfTheScan() = runBlocking {
        source.slowScan = true; source.publishBeforeWait = true
        connect(); await { it.connected && it.storageReady }
        controller.loadPhotos(PhotoLoadOptions())
        await { it.scanning && it.photos.isNotEmpty() }
        assertTrue(source.scanning)
        controller.pausePhotoScan()
        await { it.scanPaused && !it.busy }
        assertFalse(source.scanning)
        assertFalse(controller.state.value.photosCurrent)
        assertEquals(listOf(Source.photo(1)), controller.state.value.photos)
        controller.selectVisible(controller.state.value.photos)
        assertTrue(controller.queueDownload())
        val queued = controller.javaClass.getDeclaredField("queued").apply { isAccessible = true }.get(controller) as List<*>
        assertEquals(listOf(Source.photo(1)), queued)
        controller.failToStart("test cleanup")
        source.slowScan = false
        controller.refresh(); await { it.photosCurrent }
        assertFalse(controller.state.value.scanPaused)
    }
    @Test fun remoteStartsAndShootsWithNoPhotoEnumeration() = runBlocking {
        connect(); await { it.connected }; controller.openRemote()
        await { it.remote.status.live && !it.remote.busy }
        assertEquals(0,source.scans.get())
        controller.remoteAction(RemoteAction.Capture(false))
        await { source.captures.get() == 1 && !it.remote.busy }
        controller.closeRemote(); await { !it.remote.open }
        assertEquals(0,source.scans.get())
    }
    @Test fun selectingRemoteBeforeConnectingStartsItAfterHandshakeWithoutScanning() = runBlocking {
        controller.selectPage(CameraPage.REMOTE); connect()
        await { it.remote.status.live }
        assertEquals(1,source.starts.get()); assertEquals(0,source.scans.get())
    }
    @Test fun parameterControlsStayInsideRemoteSessionWithoutPhotoEnumeration() = runBlocking {
        connect(); await { it.connected }; controller.openRemote(); await { it.remote.status.live && !it.remote.busy }
        assertEquals(0,source.parameterReads.get())
        controller.remoteAction(RemoteAction.ReadParameters); await { it.remote.status.parametersLoaded && !it.remote.busy }
        assertEquals(1,source.parameterReads.get()); assertEquals(0,source.scans.get())
        controller.remoteAction(RemoteAction.SetParameter(ShootingSetting.ISO,200))
        await { it.remote.status.parameters.firstOrNull()?.property?.current == 200L && !it.remote.busy }
        controller.remoteAction(RemoteAction.Capture(false)); await { source.captures.get() == 1 && !it.remote.busy }
        controller.closeRemote(); await { !it.remote.open }
        assertEquals(1,source.parameterWrites.get()); assertEquals(0,source.scans.get())
    }
    @Test fun selectingDownloadsBeforeConnectingIsAnExplicitScanRequest() = runBlocking {
        controller.selectPage(CameraPage.PHOTOS); connect()
        await { it.photosCurrent }
        assertEquals(1,source.scans.get()); assertEquals(0,source.starts.get())
    }
    @Test fun unfinishedScanIsCancelledBeforeRemoteAndLateCallbacksAreIgnored() = runBlocking {
        source.slowScan = true
        connect(); await { it.connected }; controller.selectPage(CameraPage.PHOTOS)
        await { it.scanning && source.scans.get() == 1 }
        controller.selectPage(CameraPage.REMOTE)
        await { it.remote.status.live }
        assertFalse(source.scanning); assertFalse(controller.state.value.scanning)
        assertEquals(1,source.cancelledScans.get()); assertEquals(1,source.scans.get())
        assertTrue(controller.state.value.photos.isEmpty()); assertNotEquals(999,controller.state.value.examined)
    }
    @Test fun leavingRemoteAfterCaptureDefersRefreshUntilDownloadsAndRetainsSelection() = runBlocking {
        connect(); await { it.connected }; controller.selectPage(CameraPage.PHOTOS); await { it.photosCurrent }
        val old = controller.state.value.photos.single(); controller.toggle(old)
        controller.openRemote(); await { it.remote.status.live && !it.remote.busy }
        controller.remoteAction(RemoteAction.Capture(false)); await { source.captures.get() == 1 && !it.remote.busy }
        controller.selectPage(CameraPage.HOME); await { !it.remote.open && !it.switchingPage }
        assertEquals(1,source.scans.get()); assertFalse(controller.state.value.photosCurrent)
        controller.selectPage(CameraPage.PHOTOS); await { it.photosCurrent }
        assertEquals(2,source.scans.get()); assertEquals(2,controller.state.value.photos.size)
        assertEquals(setOf(old.key),controller.state.value.selected)
    }
    @Test fun enteringGalleryBeforeExplicitLoadDoesNotScan() = runBlocking {
        connect(); await { it.connected }
        controller.selectPage(CameraPage.PHOTOS, allowPhotoLoad = false)
        await { it.page == CameraPage.PHOTOS && !it.switchingPage }
        assertEquals(0, source.scans.get())
        controller.loadPhotos(PhotoLoadOptions())
        await { it.photosCurrent }
        assertEquals(1, source.scans.get())
    }

    @Test fun reenteringDownloadsRefreshesOnceButRepeatedTapOnCurrentPageDoesNot() = runBlocking {
        connect(); await { it.connected }; controller.selectPage(CameraPage.PHOTOS); await { it.photosCurrent }
        controller.selectPage(CameraPage.PHOTOS)
        assertEquals(1,source.scans.get())
        controller.selectPage(CameraPage.HOME); await { !it.switchingPage }
        assertEquals(1,source.scans.get())
        controller.selectPage(CameraPage.PHOTOS); await { it.photosCurrent }
        assertEquals(2,source.scans.get())
        controller.refresh(); await { it.photosCurrent }
        assertEquals(3,source.scans.get())
    }
    @Test fun albumReadFailureDoesNotBlockRemoteShootingPage() = runBlocking {
        source.failScan = true
        connect(); await { it.connected }; controller.selectPage(CameraPage.PHOTOS)
        await { !it.scanning && it.error?.contains("card scan unavailable") == true }
        controller.openRemote(); await { it.remote.status.live }
        assertEquals(1,source.scans.get()); assertEquals(1,source.starts.get())
    }
    @Test fun connectionCompletingInBackgroundDoesNotStartRemoteUntilExplicitResume() = runBlocking {
        controller.setForeground(false)
        controller.selectPage(CameraPage.REMOTE); connect(); await { it.connected }
        assertEquals(0,source.starts.get()); assertFalse(controller.state.value.remote.open)
        controller.setForeground(true)
        assertEquals(0,source.starts.get())
        controller.openRemote(); await { it.remote.status.live }
        assertEquals(1,source.starts.get()); assertEquals(0,source.scans.get())
    }

    @Test fun pairDownloadExpandsQueueWhileMarksAndDeleteSelectionStayIndependent() = runBlocking {
        val jpeg = Source.photo(1)
        val raw = jpeg.copy(handle = 2, name = jpeg.name.substringBeforeLast('.') + ".NEF", kind = PhotoKind.RAW)
        source.files = listOf(raw, jpeg)
        connect(); await { it.connected && it.storageReady }
        controller.selectPage(CameraPage.PHOTOS); await { it.photosCurrent }
        controller.toggle(raw)
        controller.markSelected()
        assertTrue(raw.importKey in controller.state.value.marked)
        controller.setRawJpegMode(RawJpegMode.PAIR)
        assertTrue(controller.queueDownload())
        val queued = controller.javaClass.getDeclaredField("queued").apply { isAccessible = true }.get(controller) as List<*>
        assertEquals(setOf(raw, jpeg), queued.toSet())
        assertEquals(setOf(raw.key), controller.state.value.selected)
        controller.failToStart("test stop")
        controller.markSelected()
        assertFalse(raw.importKey in controller.state.value.marked)
    }

}
