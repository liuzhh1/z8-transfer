package com.liuzh.z8transfer.core

import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

internal fun focusFrame(header: Int = 1024, rotation: Int = 0, centerX: Int = 3000): ByteArray {
    val jpeg = byteArrayOf(-1,-40,-1,-64,0,17,8,1,-112,2,88,3,1,17,0,2,17,0,3,17,0,-1,-39) // 600x400 SOF
    val data = ByteArray(header) + jpeg
    val offset = if (header in listOf(64,128)) 0 else 8
    fun put(p: Int, v: Int) { data[offset+p]=(v shr 8).toByte(); data[offset+p+1]=v.toByte() }
    listOf(600,400,6000,4000,3000,2000,centerX,2000,300,200,3000,2000)
        .forEachIndexed { index,value -> put(index*2,value) }
    data[offset+29] = rotation.toByte()
    return data
}

class LiveViewFocusTest {
    @Test fun newFramesRemainFreshWhenTheyArriveAheadOfTheUiTicker() {
        for (tick in 0L..2000L step 250) for (offset in 0L..200L step 25)
            assertTrue(liveFrameIsFresh(true,true,tick+offset,tick))
    }
    @Test fun actualStallsAndPausedOrMissingFramesStillDisableSelection() {
        assertTrue(liveFrameIsFresh(true,true,1000,3499))
        assertFalse(liveFrameIsFresh(true,true,1000,3500))
        assertFalse(liveFrameIsFresh(false,true,1000,1000))
        assertFalse(liveFrameIsFresh(true,false,1000,1000))
    }
    private fun info(data: ByteArray) = liveViewInfo(data,liveViewJpeg(data))
    @Test fun modernAndLegacyHeadersExposeCropAndReturnedAreaWithoutClaimingFocus() {
        for (header in listOf(64,128,384,1024)) {
            val parsed = checkNotNull(info(focusFrame(header)))
            assertEquals(1500f,parsed.geometry.left)
            assertEquals(2250 to 2500,parsed.geometry.cameraPoint(FocusPoint(.25f,.75f)))
            assertEquals(FocusRegion(.45f,.45f,.55f,.55f,false),parsed.area)
        }
    }
    @Test fun rotationMappingsRoundTripAndKeepCropCoordinates() {
        for ((rotation,degrees) in listOf(0 to 0,1 to 270,2 to 90)) {
            val g = checkNotNull(info(focusFrame(rotation=rotation))).geometry
            assertEquals(degrees,g.rotation)
            val displayed = g.displayPoint(2250f,2500f)
            assertEquals(2250 to 2500,g.cameraPoint(displayed))
        }
        val g = checkNotNull(info(focusFrame(rotation=2))).geometry
        assertEquals(2250 to 2500,g.cameraPoint(FocusPoint(.25f,.25f)))
    }
    @Test fun letterboxTapsAreIgnoredInBothPhoneOrientations() {
        val portrait = previewBounds(400f,800f,600,400)
        assertNull(portrait.point(200f,100f))
        assertEquals(FocusPoint(.5f,.5f),portrait.point(200f,400f))
        val landscape = previewBounds(800f,400f,400,600)
        assertNull(landscape.point(50f,200f))
        assertEquals(FocusPoint(.5f,.5f),landscape.point(400f,200f))
        assertNull(landscape.point(Float.NaN,200f))
        assertNull(previewBounds(0f,0f,1,1).point(0f,0f))
    }
    @Test fun unknownHeaderDimensionsCropOrRotationNeverEnableCoordinates() {
        assertNull(info(focusFrame(header=512)))
        val original = focusFrame()
        for ((offset,value) in listOf(8 to 0,12 to 0,16 to 0,20 to 0,37 to 3)) {
            val bad = original.copyOf().apply { this[offset] = value.toByte() }
            assertNull("offset $offset",info(bad))
        }
        assertNull(info(focusFrame(centerX=1000)))
        assertNull(liveViewInfo(byteArrayOf(1,2),byteArrayOf(1,2)))
    }
    @Test fun invalidAfRectangleDoesNotDisableOtherwiseValidCoordinates() {
        val data = focusFrame().apply { this[24] = 0; this[25] = 0 }
        assertNotNull(info(data)); assertNull(info(data)?.area)
    }
    @Test fun jpegSegmentLengthsAreCheckedBeforeDimensionsAreUsed() {
        val jpeg = liveViewJpeg(focusFrame())
        assertEquals(600 to 400,jpegDimensions(jpeg))
        assertNull(jpegDimensions(jpeg.copyOf(8)))
        assertNull(jpegDimensions(jpeg.copyOf().apply { this[4] = 127 }))
    }

    private class Rig(operations: Set<Int> = full) {
        var now = 1_000_000_000L
        var frame = focusFrame()
        var reject: Int? = null
        var loseMove = false
        val calls = mutableListOf<Pair<Int,List<Int>>>()
        val camera = NikonRemoteCamera(operations,clockNanos={now}) { op,args ->
            calls += op to args.toList()
            if (op == 0x9205 && loseMove) throw IOException("connection lost")
            PtpReply(if (op == reject) 0xa002 else 0x2001,if (op == 0x9203) frame else byteArrayOf())
        }
        suspend fun start(): LiveViewGeometry {
            camera.startLiveView(); camera.frame(); calls.clear()
            return checkNotNull(camera.liveViewInfo).geometry
        }
    }
    @Test fun moveAndAfAreSerializedOnceAndNeverReleaseShutterOrChangeMode() = runTest {
        val rig = Rig(); val g = rig.start()
        rig.camera.focusAt(FocusPoint(.25f,.75f),g,true)
        assertEquals(listOf(2250,2500),rig.calls.single { it.first == 0x9205 }.second)
        assertEquals(1,rig.calls.count { it.first == 0x90c1 })
        assertTrue(rig.calls.indexOfFirst { it.first == 0x9205 } < rig.calls.indexOfFirst { it.first == 0x90c1 })
        assertTrue(rig.calls.none { it.first in listOf(0x9207,0x100e,0x1016) })
    }
    @Test fun moveOnlyWorksWithoutAfCapability() = runTest {
        val rig = Rig(full-0x90c1); val g = rig.start()
        rig.camera.focusAt(FocusPoint(.5f,.5f),g,false)
        assertEquals(1,rig.calls.count { it.first == 0x9205 }); assertTrue(rig.calls.none { it.first == 0x90c1 })
    }
    @Test fun missingCapabilityInvalidPointsAndUnsupportedAfIssueNoCommands() = runTest {
        for (rig in listOf(Rig(full-0x9205),Rig(full-0x90c1))) {
            val g = rig.start()
            try { rig.camera.focusAt(FocusPoint(.5f,.5f),g,true); fail() } catch (_: IllegalStateException) { }
            assertTrue(rig.calls.isEmpty())
        }
        val rig = Rig(); val g = rig.start()
        for (point in listOf(FocusPoint(Float.NaN,0f),FocusPoint(-.1f,.5f),FocusPoint(.5f,1.1f))) {
            try { rig.camera.focusAt(point,g,false); fail() } catch (_: IllegalArgumentException) { }
        }
        assertTrue(rig.calls.isEmpty())
    }
    @Test fun stalePausedAndChangedCropRequestsAreRejectedWithoutCommands() = runTest {
        val rig = Rig(); val old = rig.start()
        rig.frame = focusFrame(centerX=3200); rig.camera.frame(); rig.calls.clear()
        try { rig.camera.focusAt(FocusPoint(.5f,.5f),old,true); fail() } catch (_: IllegalStateException) { }
        assertTrue(rig.calls.isEmpty())
        val current = checkNotNull(rig.camera.liveViewInfo).geometry
        rig.now += 2_500_000_001L
        try { rig.camera.focusAt(FocusPoint(.5f,.5f),current,true); fail() } catch (_: IllegalStateException) { }
        assertTrue(rig.calls.isEmpty())
        rig.camera.stopLiveView(); rig.calls.clear(); assertNull(rig.camera.liveViewInfo)
        try { rig.camera.focusAt(FocusPoint(.5f,.5f),current,false); fail() } catch (_: IllegalStateException) { }
        assertTrue(rig.calls.isEmpty())
    }
    @Test fun unknownMetadataKeepsJpegButDoesNotReusePreviousCoordinates() = runTest {
        val rig = Rig(); val old = rig.start()
        rig.frame = focusFrame(header=512)
        assertNotNull(rig.camera.frame()); assertNull(rig.camera.liveViewInfo); rig.calls.clear()
        try { rig.camera.focusAt(FocusPoint(.5f,.5f),old,false); fail() } catch (_: IllegalStateException) { }
        assertTrue(rig.calls.isEmpty())
    }
    @Test fun failedMoveNeverTriggersAfAndLostResponseNeverRetries() = runTest {
        for (lost in listOf(false,true)) {
            val rig = Rig(); val g = rig.start(); rig.reject = 0x9205; rig.loseMove = lost
            try { rig.camera.focusAt(FocusPoint(.5f,.5f),g,true); fail() } catch (_: IOException) { }
            assertEquals(1,rig.calls.count { it.first == 0x9205 }); assertTrue(rig.calls.none { it.first == 0x90c1 })
        }
    }
    @Test fun afFailureExplainsThatPointCommandWasAlreadyAccepted() = runTest {
        val rig = Rig(); val g = rig.start(); rig.reject = 0x90c1
        try { rig.camera.focusAt(FocusPoint(.5f,.5f),g,true); fail() }
        catch (error: IOException) { assertTrue(error.message!!.contains("选点指令已接受")) }
        assertEquals(1,rig.calls.count { it.first == 0x9205 })
    }
    companion object { private val full = setOf(0x90c1,0x90c8,0x9201,0x9202,0x9203,0x9205,0x9207) }
}
