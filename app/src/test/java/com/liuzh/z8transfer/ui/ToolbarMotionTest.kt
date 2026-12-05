package com.liuzh.z8transfer.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import java.io.File
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.liuzh.z8transfer.AppState
import com.liuzh.z8transfer.core.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w393dp-h852dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ToolbarMotionTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    private val photos=(1..180).map { CameraPhoto("motion","Z8",1,"card","CFexpress",it,
        "DCIM/100NZ_8","DSC_%04d.JPG".format(it),1_000_000,1_793_930_400_000,1_793_930_400_000,PhotoKind.JPEG) }
    private fun state()=AppState(storageReady=true,cameraName="Nikon Z8",page=CameraPage.PHOTOS,photosCurrent=true,photos=photos)
    private fun height(tag: String)=compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.height

    @Test fun chromeAndGridInterpolateBeforeImmersiveBarsAreHidden() {
        var immersive=false
        compose.setContent { Z8Theme { TransferContent(state(),{},{},{},{},{},{},{},{},{},{null},onImmersiveChange={immersive=it}) } }
        val full=height("browser-toolbar-transition")
        val before=height("file-grid")
        snapshot("v0152-toolbar-expanded")
        compose.mainClock.autoAdvance=false
        compose.onNodeWithText("全屏浏览").performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(120)
        val mid=height("browser-toolbar-transition")
        val midGrid=height("file-grid")
        assertTrue("Toolbar must interpolate: full=$full mid=$mid, grid=$before -> $midGrid, time=${compose.mainClock.currentTime}",mid>1f && mid<full-1f)
        assertTrue("Grid must grow during the transition",midGrid>before+1f)
        compose.runOnIdle { assertFalse(immersive) }
        snapshot("v0152-toolbar-mid")
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithTag("browser-tools").assertDoesNotExist()
        assertTrue(height("file-grid")>midGrid+1f)
        compose.runOnIdle { assertTrue(immersive) }
        snapshot("v0152-toolbar-collapsed")
        compose.onNodeWithText("展开工具栏").performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(120)
        assertTrue(height("browser-toolbar-transition") in 1f..(full-1f))
        compose.runOnIdle { assertFalse(immersive) }
        compose.mainClock.advanceTimeBy(400)
        assertEquals(full,height("browser-toolbar-transition"),1f)
        assertEquals(before,height("file-grid"),1f)
    }

    @Test fun reversingDuringCollapseReturnsSmoothlyWithoutEnteringImmersiveMode() {
        val immersive=mutableListOf<Boolean>()
        compose.setContent { Z8Theme { TransferContent(state(),{},{},{},{},{},{},{},{},{},{null},onImmersiveChange={immersive+=it}) } }
        val full=height("browser-toolbar-transition")
        compose.mainClock.autoAdvance=false
        compose.onNodeWithText("全屏浏览").performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(80)
        val beforeReverse=height("browser-toolbar-transition")
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(100)
        // Reversal preserves velocity, so it may first decelerate before expanding again.
        val reversing=height("browser-toolbar-transition")
        assertTrue("Reversal must retain an intermediate frame: $beforeReverse -> $reversing",reversing>1f && reversing<full)
        compose.mainClock.advanceTimeBy(1000)
        assertEquals(full,height("browser-toolbar-transition"),1f)
        assertFalse(immersive.contains(true))
    }

    @Test fun selectionDockMovesGraduallyAndTheSameScrolledPhotoRemainsVisible() {
        compose.setContent { Z8Theme { TransferContent(state().copy(selected=setOf(photos[40].key)),
            {},{},{},{},{},{},{},{},{},{null}) } }
        compose.onNodeWithTag("file-grid").performScrollToIndex(40)
        compose.onNodeWithTag("photo-tile-${photos[40].key}").assertExists()
        val before=compose.onNodeWithTag("selection-dock").fetchSemanticsNode().boundsInRoot.bottom
        compose.mainClock.autoAdvance=false
        compose.onNodeWithText("全屏浏览").performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(120)
        val mid=compose.onNodeWithTag("selection-dock").fetchSemanticsNode().boundsInRoot.bottom
        assertTrue("dock=$before -> $mid",mid>before+1f)
        compose.mainClock.advanceTimeBy(400)
        val end=compose.onNodeWithTag("selection-dock").fetchSemanticsNode().boundsInRoot.bottom
        assertTrue(end>mid+1f)
        compose.onNodeWithTag("photo-tile-${photos[40].key}").assertExists()
        compose.onNodeWithText("展开工具栏").performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithTag("photo-tile-${photos[40].key}").assertExists()
    }
    private fun snapshot(name: String) {
        val directory=System.getProperty("z8.screenshotDir") ?: return
        compose.runOnIdle {
            val view=compose.activity.window.decorView
            val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            File(directory,"$name.png").apply { parentFile?.mkdirs() }.outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG,100,it)
            }
        }
    }

}
