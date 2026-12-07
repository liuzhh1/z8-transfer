package com.liuzh.z8transfer.core

import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class RemoteSessionTest {
    private class Camera(override val capabilities: RemoteCapabilities = RemoteCapabilities(true,true,true)) : RemoteCamera {
        val calls = mutableListOf<String>()
        var bytes: ByteArray? = byteArrayOf(1)
        var captureError: Exception? = null
        var parameterError: Exception? = null
        var pointError: Exception? = null
        override suspend fun focusAt(point: FocusPoint,geometry: LiveViewGeometry,autofocus: Boolean) {
            calls += "point:$autofocus"; delay(250); pointError?.let { throw it }
        }
        override suspend fun readParameters(): List<ShootingParameter> {
            calls += "read"; parameterError?.let { throw it }
            return listOf(ShootingParameter(ShootingSetting.ISO,DeviceProperty(0x500f,4,true,100,listOf(100,200))))
        }
        override suspend fun setParameter(setting: ShootingSetting, value: Long): List<ShootingParameter> {
            calls += "set"; delay(300); parameterError?.let { throw it }
            return listOf(ShootingParameter(setting,DeviceProperty(0x500f,4,true,value,listOf(100,200))))
        }
        override suspend fun startLiveView() { calls += "start" }
        override suspend fun stopLiveView() { calls += "stop" }
        override suspend fun frame(): ByteArray? { calls += "frame"; return bytes }
        override suspend fun focus() { calls += "focus" }
        override suspend fun capture(autofocus: Boolean, onAccepted: () -> Unit): CaptureReceipt {
            calls += "capture"; captureError?.let { throw it }; onAccepted(); return CaptureReceipt(true,"accepted")
        }
        override suspend fun close() { calls += "close" }
    }
    @Test fun pollingPauseCaptureResumeAndCancellationAreSerialized() = runTest {
        val c = Camera(); val session = RemoteSession(c)
        var status = RemoteStatus(); var frames = 0; var accepted = 0
        val job = launch { session.run({status=it},{frames++},{accepted++},{throw it}) }
        runCurrent(); advanceTimeBy(400); runCurrent(); assertTrue(frames >= 3)
        assertTrue(session.submit(RemoteAction.Pause)); advanceTimeBy(130); runCurrent()
        assertFalse(status.live)
        val before = frames; advanceTimeBy(1000); assertEquals(before,frames)
        assertTrue(session.submit(RemoteAction.Capture(false)))
        assertFalse(session.submit(RemoteAction.Capture(false)))
        runCurrent(); assertEquals(1,accepted); assertEquals(1,c.calls.count { it=="capture" })
        assertTrue(session.submit(RemoteAction.Start)); runCurrent(); assertTrue(status.live)
        job.cancelAndJoin(); assertEquals("close",c.calls.last())
        assertFalse(session.submit(RemoteAction.Start))
    }
    @Test fun unknownShutterResultBlocksFurtherShotsButStillCleansUp() = runTest {
        val c = Camera(RemoteCapabilities(false,true,false)).apply { captureError = CaptureUncertainException("unknown",IOException()) }
        val session = RemoteSession(c); var status = RemoteStatus()
        val job = launch { session.run({status=it},{},{},{throw it}) }
        runCurrent(); session.submit(RemoteAction.Capture(false)); runCurrent()
        assertTrue(status.captureBlocked)
        session.submit(RemoteAction.Capture(false)); runCurrent()
        assertEquals(1,c.calls.count { it=="capture" })
        job.cancelAndJoin(); assertEquals("close",c.calls.last())
    }
    @Test fun repeatedFrameFailuresPauseStreamAndAllowExplicitRestart() = runTest {
        val c = Camera(); val session = RemoteSession(c); var status = RemoteStatus()
        val job = launch { session.run({status=it},{throw IOException("bad jpeg")},{},{throw it}) }
        runCurrent(); advanceTimeBy(400); runCurrent()
        assertFalse(status.live); assertEquals("bad jpeg",status.error)
        assertTrue(c.calls.contains("stop"))
        session.submit(RemoteAction.Start); runCurrent(); assertTrue(status.live)
        job.cancelAndJoin(); assertEquals("close",c.calls.last())
    }
    @Test fun parametersLoadLazilyAndWritesSerializeWithFramePollingAndShutter() = runTest {
        val c = Camera(); val session = RemoteSession(c); var status = RemoteStatus()
        val job = launch { session.run({status=it},{},{},{throw it}) }
        runCurrent(); advanceTimeBy(250); runCurrent()
        assertFalse(c.calls.contains("read")); assertFalse(c.calls.contains("set"))
        session.submit(RemoteAction.ReadParameters); advanceTimeBy(130); runCurrent()
        assertTrue(status.parametersLoaded); assertEquals(100L,status.parameters.single().property!!.current)
        session.submit(RemoteAction.SetParameter(ShootingSetting.ISO,200)); advanceTimeBy(130); runCurrent()
        assertTrue(status.busy); assertEquals(100L,status.parameters.single().property!!.current)
        val frames = c.calls.count { it == "frame" }
        assertFalse(session.submit(RemoteAction.Capture(false)))
        advanceTimeBy(100); runCurrent(); assertEquals(frames,c.calls.count { it == "frame" })
        advanceTimeBy(400); runCurrent()
        assertEquals(200L,status.parameters.single().property!!.current); assertFalse(status.busy); assertTrue(status.live)
        session.submit(RemoteAction.Capture(false)); advanceTimeBy(130); runCurrent()
        assertEquals(1,c.calls.count { it == "capture" })
        job.cancelAndJoin()
    }
    @Test fun parameterFailureClearsUnverifiedValuesAndKeepsShutterAvailable() = runTest {
        val c = Camera(); val session = RemoteSession(c); var status = RemoteStatus()
        val job = launch { session.run({status=it},{},{},{throw it}) }
        runCurrent(); session.submit(RemoteAction.ReadParameters); advanceTimeBy(130); runCurrent()
        c.parameterError = IOException("read failed")
        session.submit(RemoteAction.ReadParameters); advanceTimeBy(130); runCurrent()
        assertEquals("read failed",status.error); assertFalse(status.parametersLoaded); assertTrue(status.parameters.isEmpty())
        assertFalse(status.captureBlocked); assertTrue(status.live)
        session.submit(RemoteAction.Capture(false)); advanceTimeBy(130); runCurrent()
        assertEquals(1,c.calls.count { it == "capture" }); job.cancelAndJoin()
    }
    @Test fun groupedReadsAndTextWritesPreserveGroupAndConfirmedText() = runTest {
        val camera = object : RemoteCamera {
            override val capabilities = RemoteCapabilities(false,true,false,true)
            override val parameterCoverage = "capability report"
            var size = "8256x5504"
            fun parameter() = listOf(ShootingParameter(ShootingSetting.IMAGE_SIZE,DeviceProperty(0x5003,0xffff,true,0,emptyList(),
                currentText=size,textChoices=listOf("8256x5504","6192x4128"))))
            override suspend fun readParameterGroup(group: ShootingGroup): List<ShootingParameter> { assertEquals(ShootingGroup.QUALITY,group); return parameter() }
            override suspend fun setTextParameter(setting: ShootingSetting,value: String): List<ShootingParameter> { size=value; return parameter() }
            override suspend fun startLiveView() = Unit
            override suspend fun stopLiveView() = Unit
            override suspend fun frame(): ByteArray? = null
            override suspend fun focus() = Unit
            override suspend fun capture(autofocus: Boolean,onAccepted: () -> Unit) = CaptureReceipt(true,"ok")
            override suspend fun close() = Unit
        }
        val session = RemoteSession(camera); var status = RemoteStatus()
        val job = launch { session.run({status=it},{},{},{throw it}) }; runCurrent()
        session.submit(RemoteAction.ReadParameterGroup(ShootingGroup.QUALITY)); runCurrent()
        assertEquals(ShootingGroup.QUALITY,status.parameterGroup); assertEquals("capability report",status.parameterCoverage)
        session.submit(RemoteAction.SetTextParameter(ShootingSetting.IMAGE_SIZE,"6192x4128")); runCurrent()
        assertEquals("6192x4128",status.parameters.single().currentLabel); assertTrue(status.parametersLoaded); assertFalse(status.busy)
        job.cancelAndJoin()
    }
    @Test fun pointRequestsBlockDuplicateActionsReportAcceptanceAndKeepStreaming() = runTest {
        val c = Camera(); val session = RemoteSession(c); var status = RemoteStatus()
        val job = launch { session.run({status=it},{},{},{throw it}) }; runCurrent()
        val g = checkNotNull(liveViewInfo(focusFrame(),liveViewJpeg(focusFrame()))).geometry
        val action = RemoteAction.FocusAt(FocusPoint(.25f,.75f),g)
        assertTrue(session.submit(action)); advanceTimeBy(130); runCurrent()
        assertEquals(FocusRequestPhase.SENDING,status.focusRequest?.phase); assertTrue(status.busy)
        assertFalse(session.submit(action)); assertFalse(session.submit(RemoteAction.Capture(false)))
        advanceTimeBy(300); runCurrent()
        assertEquals(FocusRequestPhase.ACCEPTED,status.focusRequest?.phase)
        assertTrue(status.message.contains("合焦请以画面为准")); assertTrue(status.live)
        assertFalse(status.busy); assertTrue(c.calls.none { it == "capture" })
        assertEquals(1,c.calls.count { it.startsWith("point:") })
        session.submit(RemoteAction.Pause); advanceTimeBy(130); runCurrent(); assertNull(status.focusRequest)
        job.cancelAndJoin()
    }
    @Test fun pointFailureDoesNotStopMonitorOrBlockShutterAndCanBeExplicitlyRetried() = runTest {
        val c = Camera().apply { pointError = IOException("机身拒绝选点") }
        val session = RemoteSession(c); var status = RemoteStatus()
        val job = launch { session.run({status=it},{},{},{throw it}) }; runCurrent()
        val g = checkNotNull(liveViewInfo(focusFrame(),liveViewJpeg(focusFrame()))).geometry
        val action = RemoteAction.FocusAt(FocusPoint(.5f,.5f),g,false)
        session.submit(action); advanceTimeBy(500); runCurrent()
        assertEquals(FocusRequestPhase.FAILED,status.focusRequest?.phase); assertEquals("机身拒绝选点",status.error)
        assertTrue(status.live); assertFalse(status.captureBlocked)
        c.pointError = null; session.submit(action); advanceTimeBy(500); runCurrent()
        assertEquals(FocusRequestPhase.ACCEPTED,status.focusRequest?.phase); assertNull(status.error)
        job.cancelAndJoin()
    }
    @Test fun userCommandWakesTheFrameWaitWithoutWaitingForAnotherTick() = runTest {
        val c = Camera(); val session = RemoteSession(c)
        val job = launch { session.run({},{},{},{throw it}) }; runCurrent()
        assertTrue(session.submit(RemoteAction.Focus)); runCurrent()
        assertTrue("AF should run without advancing the 125 ms frame clock",c.calls.contains("focus"))
        assertEquals(1,c.calls.count { it=="focus" }); job.cancelAndJoin()
    }
    @Test fun exposureCacheSurvivesOtherGroupsAndManualRefresh() = runTest {
        val c=Camera(); val session=RemoteSession(c); var status=RemoteStatus()
        val job=launch { session.run({status=it},{},{},{throw it}) }; runCurrent()
        session.submit(RemoteAction.ReadParameters); runCurrent()
        assertEquals(100L,status.quickParameters.single().property!!.current)
        session.submit(RemoteAction.ReadParameterGroup(ShootingGroup.FOCUS)); runCurrent()
        assertEquals(ShootingGroup.FOCUS,status.parameterGroup)
        assertEquals(100L,status.quickParameters.single().property!!.current)
        session.submit(RemoteAction.ReadParameters); runCurrent()
        assertEquals(100L,status.quickParameters.single().property!!.current)
        job.cancelAndJoin()
    }
    @Test fun commandsAtTheFrameTimeoutBoundaryAreNeitherLostNorRepeated() = runTest {
        val c=Camera(); val session=RemoteSession(c)
        val job=launch { session.run({},{},{},{throw it}) }; runCurrent()
        repeat(12) { index ->
            advanceTimeBy(125)
            assertTrue(session.submit(RemoteAction.Focus)); runCurrent()
            assertEquals(index+1,c.calls.count { it=="focus" })
        }
        job.cancelAndJoin()
    }
}
