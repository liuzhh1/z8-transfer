package com.liuzh.z8transfer.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.liuzh.z8transfer.RemoteUiState
import com.liuzh.z8transfer.core.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CameraUiRefinementTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Before fun clearOverlayPreferences() { compose.activity.getSharedPreferences("parameter-overlay",0).edit().clear().commit() }

    @Test fun handleAppearsForFastScrollingAndFadesAfterInactivity() {
        compose.setContent {
            val grid = rememberLazyGridState()
            Box(Modifier.size(360.dp,500.dp)) {
                LazyVerticalGrid(GridCells.Fixed(3), state = grid, modifier = Modifier.fillMaxSize().testTag("scroll-surface")) {
                    items(600) { Box(Modifier.height(100.dp).padding(2.dp).background(Color.Gray)) }
                }
                GridPageHandle(grid,600,3)
            }
        }
        fun hidden() = compose.onNodeWithTag("page-handle").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,"已隐藏"))
        hidden()
        compose.onNodeWithTag("scroll-surface").performTouchInput {
            swipe(center,center.copy(y=center.y-80),durationMillis=1200)
        }
        hidden()
        compose.onNodeWithTag("scroll-surface").performTouchInput { swipeUp(durationMillis=120) }
        compose.onNodeWithTag("page-handle").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,"已显示"))
        compose.mainClock.advanceTimeBy(1500)
        hidden()
        // Accessibility can still seek while the visual indicator is hidden.
        compose.onNodeWithTag("page-handle").performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
    }

    @Test fun rulerWritesAutomaticallyAndKeepsSelectedValueDuringWriteAndReadback() {
        val iso = ShootingParameter(ShootingSetting.ISO,DeviceProperty(0x500f,4,true,100,listOf(100,200,400,800)))
        var remote by mutableStateOf(RemoteUiState(open=true,frame=scene(), status=RemoteStatus(parameters=listOf(iso),parametersLoaded=true)))
        val actions = mutableListOf<RemoteAction>()
        compose.setContent { Z8Theme { RemoteCameraContent(remote,RemoteCapabilities(true,true,true,true), { actions += it }, {}) } }
        compose.onNodeWithTag("quick-ISO").performClick()
        compose.onNodeWithTag("parameter-ruler").assertIsDisplayed().performSemanticsAction(SemanticsActions.SetProgress) { it(2f) }
        compose.waitForIdle()
        compose.onNodeWithTag("parameter-draft-value").assertTextEquals("400")
        compose.onNodeWithTag("parameter-confirmed-value").assertDoesNotExist()
        compose.onNodeWithTag("parameter-apply").assertDoesNotExist()
        assertTrue(actions.isNotEmpty())
        assertEquals(RemoteAction.SetParameter(ShootingSetting.ISO,400),actions.last())
        assertTrue(actions.all { it is RemoteAction.SetParameter && it.setting == ShootingSetting.ISO })
        val writesBeforeReadback=actions.toList()
        compose.runOnIdle { remote=remote.copy(pending=true) }
        compose.onNodeWithTag("parameter-ruler").assertIsDisplayed()
        compose.onNodeWithTag("parameter-draft-value").assertTextEquals("400")
        compose.onNodeWithTag("quick-ISO").assertIsDisplayed()
        compose.runOnIdle { remote=remote.copy(pending=false,status=remote.status.copy(parameters=listOf(iso.copy(property=iso.property!!.copy(current=400))))) }
        compose.onNodeWithTag("parameter-draft-value").assertTextEquals("400")
        compose.onNodeWithTag("parameter-confirmed-value").assertDoesNotExist()
        compose.onNodeWithTag("parameter-apply").assertDoesNotExist()
        assertEquals(writesBeforeReadback,actions)
        snapshot("v0171-ruler-automatic")
    }

    @Test fun failedAutomaticWriteRestoresRulerWithoutSubmittingAgain() {
        val iso=ShootingParameter(ShootingSetting.ISO,DeviceProperty(0x500f,4,true,100,listOf(100,200,400)))
        val actions=mutableListOf<RemoteAction>()
        var remote by mutableStateOf(RemoteUiState(open=true,status=RemoteStatus(parameters=listOf(iso),parametersLoaded=true)))
        compose.setContent { Z8Theme { RemoteCameraContent(remote,RemoteCapabilities(true,true,true,true),{ actions+=it },{}) } }
        compose.onNodeWithTag("quick-ISO").performClick()
        compose.onNodeWithTag("parameter-ruler").performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        compose.waitForIdle()
        val writes=actions.toList()
        compose.runOnIdle { remote=remote.copy(status=remote.status.copy(error="相机拒绝设置")) }
        compose.onNodeWithTag("parameter-draft-value").assertTextEquals("100")
        compose.onNodeWithTag("parameter-ruler").assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo,
            androidx.compose.ui.semantics.ProgressBarRangeInfo(0f,0f..2f,1)))
        compose.waitForIdle()
        assertEquals(writes,actions)
    }

    @Test fun quickParameterClickOpensEditorWithoutWritingAndRepeatedClickTogglesClosed() {
        val iso=ShootingParameter(ShootingSetting.ISO,DeviceProperty(0x500f,4,true,100,listOf(100,200,400)))
        val actions=mutableListOf<RemoteAction>()
        compose.setContent { Z8Theme { RemoteCameraContent(
            RemoteUiState(open=true,frame=scene(),status=RemoteStatus(parameters=listOf(iso),parametersLoaded=true)),
            RemoteCapabilities(true,true,true,true),{ actions+=it },{}) } }
        compose.onNodeWithTag("shooting-parameters-panel").assertDoesNotExist()
        compose.onNodeWithTag("quick-ISO").assertIsDisplayed().performClick()
        compose.onNodeWithTag("parameter-ruler").assertIsDisplayed()
        compose.onNodeWithTag("parameter-draft-value").assertTextEquals("100")
        compose.onNodeWithTag("parameter-apply").assertDoesNotExist()
        compose.onNodeWithTag("parameter-confirmed-value").assertDoesNotExist()
        assertTrue(actions.isEmpty())
        compose.onNodeWithTag("quick-ISO").assertIsDisplayed().performClick()
        compose.onNodeWithTag("shooting-parameters-panel").assertDoesNotExist()
        compose.onNodeWithTag("parameter-ruler").assertDoesNotExist()
        compose.onNodeWithTag("quick-ISO").assertIsDisplayed().performClick()
        compose.onNodeWithTag("parameter-ruler").assertIsDisplayed()
        compose.onNodeWithTag("parameter-value-200").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("parameter-draft-value").assertTextEquals("200")
        assertEquals(listOf(RemoteAction.SetParameter(ShootingSetting.ISO,200)),actions)
        compose.onNodeWithTag("parameter-value-200").performClick()
        compose.waitForIdle()
        assertEquals(listOf(RemoteAction.SetParameter(ShootingSetting.ISO,200)),actions)
        compose.onNodeWithTag("quick-ISO").performClick()
        compose.onNodeWithTag("shooting-parameters-panel").assertDoesNotExist()
        assertEquals(listOf(RemoteAction.SetParameter(ShootingSetting.ISO,200)),actions)
    }

    @Test fun monitorSettingsControlRgbThresholdAndKeepShutterAvailable() {
        compose.setContent { Z8Theme { RemoteCameraContent(RemoteUiState(open=true,frame=scene(), status=RemoteStatus(live=true), receivedAt=android.os.SystemClock.elapsedRealtime()),
            RemoteCapabilities(true,true,true,true), {}, {}) } }
        compose.onNodeWithTag("monitor-toggle-histogram").performClick()
        compose.onNodeWithTag("monitor-toggle-zebra").performClick()
        compose.onNodeWithTag("monitor-settings").performClick()
        compose.onNodeWithTag("histogram-rgb").performClick()
        compose.onNodeWithTag("zebra-threshold").performSemanticsAction(SemanticsActions.SetProgress) { it(250f) }
        compose.onNodeWithText("完成").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithTag("monitor-histogram").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("RGB").assertIsDisplayed()
        compose.onNodeWithText("ZEBRA ≥250",substring=true).assertIsDisplayed()
        compose.onNodeWithTag("monitor-zebra").assertIsDisplayed()
        compose.onNodeWithTag("remote-shutter").assertIsEnabled()
        snapshot("v015-monitor-rgb")
    }

    @Test fun galleryUsesSquareTilesAndTheFullWidthWithoutAReservedScrollGutter() {
        val files=(1..12).map { CameraPhoto("test", "Z8", 1, "card", "CFexpress", it,
            "DCIM/100NZ_8", "DSC_%04d.JPG".format(it), 12_000_000L, 1_793_930_400_000L, 1_793_930_400_000L, PhotoKind.JPEG) }
        val bitmap=scene()
        compose.setContent { Z8Theme { TransferContent(com.liuzh.z8transfer.AppState(storageReady=true,cameraName="Nikon Z8",
            page=CameraPage.PHOTOS,photosCurrent=true,photos=files), {}, {}, {}, {}, {}, {}, {}, {}, {}, { bitmap }, cachedThumbnail={ bitmap }) } }
        val grid=compose.onNodeWithTag("file-grid").fetchSemanticsNode().boundsInRoot
        val first=compose.onNodeWithTag("photo-tile-${files.first().key}").fetchSemanticsNode().boundsInRoot
        val second=compose.onNodeWithTag("photo-tile-${files[1].key}").fetchSemanticsNode().boundsInRoot
        assertEquals(first.width, first.height, 1f)
        assertEquals(first.width, second.width, 1f)
        assertTrue("No permanent right gutter", grid.right-second.right <= 10f)
        snapshot("v015-gallery")
    }

    private fun scene(): Bitmap = Bitmap.createBitmap(720,480,Bitmap.Config.ARGB_8888).apply {
        val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        val canvas=Canvas(this)
        paint.shader=LinearGradient(0f,0f,0f,480f,0xFF6A94B5.toInt(),0xFFE9EDF3.toInt(),Shader.TileMode.CLAMP)
        canvas.drawRect(0f,0f,720f,480f,paint)
        paint.shader=null; paint.color=0xFF263E50.toInt()
        canvas.drawPath(android.graphics.Path().apply { moveTo(0f,360f);lineTo(230f,100f);lineTo(480f,400f);lineTo(720f,260f);lineTo(720f,480f);lineTo(0f,480f);close() },paint)
        paint.color=0xFFFFFFFF.toInt()
        canvas.drawPath(android.graphics.Path().apply { moveTo(130f,214f);lineTo(230f,100f);lineTo(333f,225f);lineTo(260f,198f);lineTo(220f,230f);close() },paint)
    }
    private fun snapshot(name: String) {
        val dir = System.getProperty("z8.screenshotDir") ?: return
        compose.runOnIdle {
            val view=compose.activity.window.decorView
            val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            File(dir,"$name.png").apply { parentFile?.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
        }
    }
}
