package com.liuzh.z8transfer.ui

import android.graphics.Bitmap
import com.liuzh.z8transfer.core.analyzeMonitor
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class MonitorFrameIdentityTest {
    @Test fun equalDimensionsNeverAuthorizeAnOverlayFromADifferentFrame() {
        val a=Bitmap.createBitmap(8,8,Bitmap.Config.ARGB_8888)
        val b=Bitmap.createBitmap(8,8,Bitmap.Config.ARGB_8888)
        val analysis=PreviewAnalysis(a,10,100,8,8,analyzeMonitor(IntArray(64),8,8,true,true),null,null)
        assertTrue(analysis.matches(a,10,100))
        assertFalse(analysis.matches(b,10,100))
        assertFalse(analysis.matches(a,11,100))
        assertFalse(analysis.matches(a,10,101))
    }
}
