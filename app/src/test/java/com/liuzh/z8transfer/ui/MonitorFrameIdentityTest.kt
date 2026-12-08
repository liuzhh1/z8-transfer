package com.liuzh.z8transfer.ui

import android.graphics.Bitmap
import com.liuzh.z8transfer.core.LiveViewGeometry
import com.liuzh.z8transfer.core.LiveViewInfo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class MonitorFrameIdentityTest {
    @Test fun analysisRetainsTheSourceBitmapAndItsFrameMetadata() = runBlocking {
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val info = LiveViewInfo(LiveViewGeometry(8, 8, 8, 8, 8, 8, 4, 4))
        val frame = MonitorFrame(bitmap, 10, 100, info)
        val analysis = analyzePreview(frame, MonitorOptions(true, true, 235, 38))
        assertSame(frame, analysis.source)
        assertSame(bitmap, analysis.source.bitmap)
        assertSame(info, analysis.source.info)
        assertEquals(8, analysis.mask?.width)
        assertEquals(8, analysis.overlay?.height)
    }
}
