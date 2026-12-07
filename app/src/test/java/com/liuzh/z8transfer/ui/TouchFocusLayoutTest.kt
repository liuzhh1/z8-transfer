package com.liuzh.z8transfer.ui

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.liuzh.z8transfer.RemoteUiState
import com.liuzh.z8transfer.core.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35],qualifiers = "w393dp-h852dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TouchFocusLayoutTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val geometry = LiveViewGeometry(600,400,6000,4000,3000,2000,3000,2000)
    private val capabilities = RemoteCapabilities(true,true,true,true,true)
    private fun state() = RemoteUiState(open=true,status=RemoteStatus(live=true),
        frame=Bitmap.createBitmap(600,400,Bitmap.Config.ARGB_8888),receivedAt=SystemClock.elapsedRealtime(),
        liveViewInfo=LiveViewInfo(geometry,FocusRegion(.46f,.46f,.54f,.54f,false)))

    @Test fun tappingImageSendsNormalizedPointAndLetterboxDoesNothing() {
        val actions = mutableListOf<RemoteAction>(); val initial = state()
        compose.setContent { Z8Theme { RemoteCameraContent(initial,capabilities,{actions+=it},{}) } }
        compose.onNodeWithTag("live-view-focus").performTouchInput { click(Offset(center.x,1f)) }
        assertTrue(actions.isEmpty())
        compose.onNodeWithTag("live-view-focus").performTouchInput { click(center) }
        val action = actions.single() as RemoteAction.FocusAt
        assertEquals(.5f,action.point.x,.005f); assertEquals(.5f,action.point.y,.005f)
        assertEquals(geometry,action.geometry); assertTrue(action.autofocus)
        compose.onNodeWithTag("remote-shutter").assertIsDisplayed()
    }
    @Test fun modeSwitchChangesOnlyPointActionAndFullscreenStillAcceptsPoints() {
        val actions = mutableListOf<RemoteAction>(); var current by mutableStateOf(state())
        compose.setContent { Z8Theme { RemoteCameraContent(current,capabilities,{actions+=it},{}) } }
        compose.onNodeWithTag("touch-focus-mode").performClick()
        compose.onNodeWithTag("monitor-fullscreen").performClick()
        compose.onNodeWithTag("live-view-focus").performTouchInput { click(center) }
        assertFalse((actions.single() as RemoteAction.FocusAt).autofocus)
        assertTrue(actions.none { it is RemoteAction.Capture || it is RemoteAction.SetParameter })
        compose.runOnIdle { current=current.copy(status=current.status.copy(
            focusRequest=FocusRequest(FocusPoint(.5f,.5f),geometry,FocusRequestPhase.ACCEPTED),message="选点指令已接受，未触发 AF")) }
        System.getProperty("z8.screenshotDir")?.let { directory ->
            compose.runOnIdle {
                val file = java.io.File(directory,"v0160-touch-focus.png").apply { parentFile?.mkdirs() }
                val view=compose.activity.window.decorView
                val image=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
                view.draw(android.graphics.Canvas(image))
                file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG,100,it) }
            }
        }
    }
    @Test fun pausedBusyUnknownAndUnsupportedStatesNeverSendPointCommands() {
        val actions = mutableListOf<RemoteAction>(); val initial = state()
        var current by mutableStateOf(initial)
        var caps by mutableStateOf(capabilities)
        compose.setContent { Z8Theme { RemoteCameraContent(current,caps,{actions+=it},{}) } }
        for (s in listOf(initial.copy(status=RemoteStatus(live=false)),
            initial.copy(status=RemoteStatus(live=true,busy=true)),initial.copy(liveViewInfo=null),
            initial.copy(receivedAt=SystemClock.elapsedRealtime()-3000))) {
            compose.runOnIdle { current=s }
            compose.onNodeWithTag("live-view-focus").performTouchInput { click(center) }
        }
        compose.runOnIdle { current=initial; caps=capabilities.copy(focusPoint=false) }
        compose.onNodeWithTag("live-view-focus").performTouchInput { click(center) }
        assertTrue(actions.isEmpty())
    }
    @Test fun incomingFramesDoNotFlashTheHintOrCancelAFingerAlreadyOnTheImage() {
        val actions=mutableListOf<RemoteAction>()
        var current by mutableStateOf(state())
        compose.setContent { Z8Theme { RemoteCameraContent(current,capabilities,{actions+=it},{}) } }
        compose.onNodeWithTag("live-view-focus").performTouchInput { down(center) }
        repeat(8) {
            compose.runOnIdle { current=current.copy(receivedAt=SystemClock.elapsedRealtime()+125,frameNumber=current.frameNumber+1) }
            compose.onNodeWithTag("touch-focus-hint").assertTextContains("黄框",substring=true)
            compose.onNodeWithTag("live-view-focus")
                .assertContentDescriptionEquals("点按实时画面选择对焦点")
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,"机身对焦区域已显示"))
        }
        compose.onNodeWithTag("live-view-focus").performTouchInput { up() }
        assertEquals(1,actions.filterIsInstance<RemoteAction.FocusAt>().size)
    }
    @Test fun exposureStripShowsLoadingThenRetainsCommonValuesWhenChangingGroups() {
        val iso=ShootingParameter(ShootingSetting.ISO,DeviceProperty(0x500f,4,true,3200,listOf(3200,6400)))
        var current by mutableStateOf(state())
        compose.setContent { Z8Theme { RemoteCameraContent(current,capabilities,{},{}) } }
        compose.onNodeWithTag("quick-ISO").assertTextContains("读取中…",substring=true)
        compose.runOnIdle { current=current.copy(status=current.status.copy(quickParameters=listOf(iso),
            parameterGroup=ShootingGroup.FOCUS,parametersLoaded=true)) }
        compose.onNodeWithTag("quick-ISO").assertTextContains("3200",substring=true)
    }
}
