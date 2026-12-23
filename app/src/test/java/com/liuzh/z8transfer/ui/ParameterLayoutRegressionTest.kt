package com.liuzh.z8transfer.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w393dp-h852dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ParameterLayoutRegressionTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    @Before fun clearOverlayPreferences() { compose.activity.getSharedPreferences("parameter-overlay",0).edit().clear().commit() }
    private val iso=ShootingParameter(ShootingSetting.ISO,DeviceProperty(0x500f,4,true,100,listOf(100,200,400)))

    @Test fun enlargedFontAndReducedViewportKeepAutomaticEditorAndQuickNavigationVisible() {
        val actions=mutableListOf<RemoteAction>()
        compose.setContent {
            val d=LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density,1.8f)) {
                Box(Modifier.height(440.dp)) { Z8Theme { RemoteCameraContent(
                    RemoteUiState(open=true,status=RemoteStatus(parameters=listOf(iso),parametersLoaded=true)),
                    RemoteCapabilities(true,true,true,true),{ actions+=it },{}) } }
            }
        }
        compose.onNodeWithTag("quick-ISO").performClick()
        compose.onNodeWithTag("shooting-parameters-panel").assertIsDisplayed()
        compose.onNodeWithTag("live-view-frame").assertIsDisplayed()
        compose.onNodeWithTag("parameter-apply").assertDoesNotExist()
        compose.onNodeWithTag("parameter-confirmed-value").assertDoesNotExist()
        compose.onNodeWithTag("parameter-appearance").assertIsDisplayed()
        compose.onNodeWithTag("quick-ISO").assertIsDisplayed()
        compose.onNodeWithTag("remote-shutter").assertIsDisplayed()
        compose.onNodeWithTag("parameter-ruler").assertIsDisplayed()
        compose.onNodeWithTag("parameter-value-200").performClick()
        compose.waitForIdle()
        capture("compact-after-select")
        compose.onNodeWithTag("parameter-draft-value").assertTextEquals("200")
        assertEquals(listOf(RemoteAction.SetParameter(ShootingSetting.ISO,200)),actions)
        val root=compose.onNodeWithTag("remote-camera").fetchSemanticsNode().boundsInRoot
        val control=compose.onNodeWithTag("parameter-control-surface").fetchSemanticsNode().boundsInRoot
        assertTrue(control.bottom<=root.bottom)
        compose.onNodeWithTag("quick-ISO").performClick()
        compose.onNodeWithTag("shooting-parameters-panel").assertDoesNotExist()
    }

    @Test fun expandedPanelMakesLongNamesValuesAndReasonsScrollableWithoutEllipsis() {
        val reason="本 App 尚未适配此设置；请使用相机机身设置，此说明应当完整显示并可滚动查看，不能在固定高度内被截断。"
        val parameter=ShootingParameter(ShootingSetting.SUBJECT_DETECTION,reason=reason)
        var state by mutableStateOf(RemoteUiState(open=true,status=RemoteStatus(parameters=listOf(parameter),parametersLoaded=true)))
        compose.setContent { Z8Theme { RemoteCameraContent(state,RemoteCapabilities(true,true,true,true),{}, {}) } }
        compose.onNodeWithTag("remote-parameters").performClick()
        val before=compose.onNodeWithTag("shooting-parameters-panel").fetchSemanticsNode().boundsInRoot.height
        compose.onNodeWithTag("parameter-expand").performClick()
        val after=compose.onNodeWithTag("shooting-parameters-panel").fetchSemanticsNode().boundsInRoot.height
        assertTrue(after>before*1.2f)
        compose.onNodeWithText(reason).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("还原布局").performClick()
        compose.onNodeWithTag("live-view-frame").assertIsDisplayed()
    }

    @Test fun appearanceSettingsAreOnlyAvailableInsideTheScaleEditor() {
        val mode = ShootingParameter(ShootingSetting.MODE, DeviceProperty(0x500e, 4, true, 1, listOf(1, 2, 3, 4)))
        compose.setContent { Z8Theme { RemoteCameraContent(
            RemoteUiState(open = true, status = RemoteStatus(parameters = listOf(mode, iso), parametersLoaded = true)),
            RemoteCapabilities(true, true, true, true), {}, {}) } }

        compose.onNodeWithTag("remote-parameters").performClick()
        compose.onNodeWithTag("parameter-appearance").assertDoesNotExist()
        compose.onNodeWithTag("parameter-expand").performClick()
        compose.onNodeWithTag("parameter-appearance").assertDoesNotExist()
        compose.onNodeWithTag("parameter-MODE").performClick()
        compose.onNodeWithTag("parameter-value-1").assertIsDisplayed()
        compose.onNodeWithTag("parameter-appearance").assertDoesNotExist()

        compose.onNodeWithTag("quick-APERTURE").performClick()
        compose.onNodeWithText("参数暂不可用，请刷新").assertIsDisplayed()
        compose.onNodeWithTag("parameter-appearance").assertDoesNotExist()
        compose.onNodeWithTag("quick-ISO").performClick()
        compose.onNodeWithTag("parameter-ruler").assertIsDisplayed()
        compose.onNodeWithTag("parameter-appearance").assertIsDisplayed().performClick()
        compose.onNodeWithTag("parameter-control-settings").assertIsDisplayed()
        compose.onNodeWithTag("parameter-settings-done").performClick()
        compose.onNodeWithTag("quick-ISO").performClick()
        compose.onNodeWithTag("parameter-appearance").assertDoesNotExist()
    }

    @Test fun dialAndOpacityStayInsideLiveViewAndWriteAutomatically() {
        compose.activity.getSharedPreferences("parameter-overlay", 0).edit().clear().commit()
        val actions = mutableListOf<RemoteAction>()
        compose.setContent { Z8Theme { RemoteCameraContent(
            RemoteUiState(open = true, status = RemoteStatus(parameters = listOf(iso), parametersLoaded = true)),
            RemoteCapabilities(true,true,true,true), { actions += it }, {}) } }
        compose.onNodeWithTag("quick-ISO").performClick()
        compose.onNodeWithTag("parameter-style-DIAL").assertDoesNotExist()
        compose.onNodeWithTag("parameter-appearance").performClick()
        compose.onNodeWithTag("parameter-style-DIAL").performClick()
        compose.onNodeWithTag("parameter-settings-done").performClick()
        compose.onNodeWithTag("parameter-dial").assertIsDisplayed()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(1f) }
        compose.waitForIdle()
        compose.onNodeWithTag("parameter-draft-value").assertTextEquals("200")
        compose.onNodeWithTag("parameter-apply").assertDoesNotExist()
        compose.onNodeWithTag("parameter-confirmed-value").assertDoesNotExist()
        assertEquals(listOf(RemoteAction.SetParameter(ShootingSetting.ISO, 200)), actions)
        compose.onNodeWithTag("parameter-appearance").performClick()
        compose.onNodeWithTag("parameter-opacity").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(.65f) }
        compose.onNodeWithText("控件透明度 65%").assertIsDisplayed()
        compose.onNodeWithTag("parameter-settings-done").performClick()
        compose.onNodeWithTag("parameter-opacity").assertDoesNotExist()
        compose.onNodeWithTag("parameter-control-surface").assert(SemanticsMatcher.expectValue(
            androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "控件透明度 65%"))
        val frame = compose.onNodeWithTag("live-view-frame").fetchSemanticsNode().boundsInRoot
        val panel = compose.onNodeWithTag("shooting-parameters-panel").fetchSemanticsNode().boundsInRoot
        assertTrue(panel.left >= frame.left && panel.right <= frame.right)
        assertTrue(panel.top >= frame.top && panel.bottom <= frame.bottom)
        compose.onNodeWithTag("parameter-appearance").performClick()
        compose.onNodeWithTag("parameter-style-RULER").performClick()
        compose.onNodeWithTag("parameter-settings-done").performClick()
        compose.onNodeWithTag("parameter-ruler").assertIsDisplayed()
        compose.onNodeWithTag("parameter-draft-value").assertTextEquals("200")
        compose.activity.getSharedPreferences("parameter-overlay", 0).edit().clear().commit()
    }

    @Test fun readbackDuringDialDragKeepsGestureAndClearsPendingOnRelease() {
        compose.activity.getSharedPreferences("parameter-overlay", 0).edit().putString("style", "DIAL").commit()
        val actions = mutableListOf<RemoteAction>()
        var remote by mutableStateOf(RemoteUiState(open=true,status=RemoteStatus(parameters=listOf(iso),parametersLoaded=true)))
        compose.setContent { Z8Theme { RemoteCameraContent(remote, RemoteCapabilities(true,true,true,true), { actions += it }, {}) } }
        compose.onNodeWithTag("quick-ISO").performClick()
        compose.onNodeWithTag("parameter-dial").performTouchInput {
            down(androidx.compose.ui.geometry.Offset(width * .4f, height * .3f))
            moveBy(androidx.compose.ui.geometry.Offset(width * .11f, 0f))
        }
        compose.waitForIdle()
        val first = actions.filterIsInstance<RemoteAction.SetParameter>().last()
        compose.runOnIdle { remote = remote.copy(status=remote.status.copy(parameters=listOf(iso.copy(property=iso.property!!.copy(current=first.value))))) }
        compose.onNodeWithTag("parameter-dial").performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(width * .25f, 0f)) }
        compose.waitForIdle()
        val last = actions.filterIsInstance<RemoteAction.SetParameter>().last()
        assertNotEquals(first.value,last.value)
        compose.runOnIdle { remote = remote.copy(status=remote.status.copy(parameters=listOf(iso.copy(property=iso.property!!.copy(current=last.value))), message = "${ShootingSetting.ISO.title}已由相机确认")) }
        compose.onNodeWithTag("parameter-dial").performTouchInput { up() }
        compose.onNodeWithText("写入中 · 等待机身回读").assertDoesNotExist()
        compose.onNodeWithText("机身回读匹配").assertIsDisplayed()
    }

    @Test fun dialMovesBeforeCrossingAStop() {
        val actions = mutableListOf<RemoteAction>()
        compose.setContent { Z8Theme { RemoteCameraContent(
            RemoteUiState(open=true,status=RemoteStatus(parameters=listOf(iso),parametersLoaded=true)),
            RemoteCapabilities(true,true,true,true), { actions += it }, {}) } }
        compose.onNodeWithTag("quick-ISO").performClick()
        compose.onNodeWithTag("parameter-appearance").performClick()
        compose.onNodeWithTag("parameter-style-DIAL").performClick()
        compose.onNodeWithTag("parameter-settings-done").performClick()
        compose.onNodeWithTag("parameter-dial").performTouchInput {
            down(androidx.compose.ui.geometry.Offset(width * .5f, height * .25f))
            moveBy(androidx.compose.ui.geometry.Offset(width * .07f, 0f))
        }
        compose.waitForIdle()
        val description = compose.onNodeWithTag("parameter-dial").fetchSemanticsNode().config[
            androidx.compose.ui.semantics.SemanticsProperties.StateDescription]
        assertTrue(description.substringAfter("盘面角度 ").toFloat() > 0f)
        assertTrue(actions.isEmpty())
        compose.onNodeWithTag("parameter-dial").performTouchInput { up() }
    }

    @Test fun dialDragUsesRealTouchAndAutomaticallySendsSelectedStops() {
        val actions=mutableListOf<RemoteAction>()
        compose.setContent { Z8Theme { RemoteCameraContent(
            RemoteUiState(open=true,status=RemoteStatus(parameters=listOf(iso),parametersLoaded=true)),
            RemoteCapabilities(true,true,true,true),{actions+=it},{}) } }
        compose.onNodeWithTag("quick-ISO").performClick()
        compose.onNodeWithTag("parameter-style-DIAL").assertDoesNotExist()
        compose.onNodeWithTag("parameter-appearance").performClick()
        compose.onNodeWithTag("parameter-style-DIAL").performClick()
        compose.onNodeWithTag("parameter-settings-done").performClick()
        compose.onNodeWithTag("parameter-dial").performTouchInput {
            swipe(androidx.compose.ui.geometry.Offset(width * .25f, height * .3f),
                androidx.compose.ui.geometry.Offset(width * .8f, height * .3f), durationMillis=350)
        }
        compose.onNodeWithTag("parameter-draft-value").assertTextEquals("400")
        compose.onNodeWithTag("parameter-apply").assertDoesNotExist()
        assertTrue(actions.isNotEmpty())
        assertTrue(actions.all { it == RemoteAction.SetParameter(ShootingSetting.ISO,200) ||
            it == RemoteAction.SetParameter(ShootingSetting.ISO,400) })
        assertEquals(RemoteAction.SetParameter(ShootingSetting.ISO,400),actions.last())
    }

    @Test fun rulerAndDialControlsMeetLiveFrameBottomWithQuickStripImmediatelyBelow() {
        compose.setContent { Z8Theme { RemoteCameraContent(
            RemoteUiState(open=true,status=RemoteStatus(parameters=listOf(iso),parametersLoaded=true)),
            RemoteCapabilities(true,true,true,true),{},{}) } }
        compose.onNodeWithTag("quick-ISO").performClick()
        fun assertBounds() {
            val frame=compose.onNodeWithTag("live-view-frame").fetchSemanticsNode().boundsInRoot
            val control=compose.onNodeWithTag("parameter-control-surface").fetchSemanticsNode().boundsInRoot
            val quick=compose.onNodeWithTag("quick-ISO").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val settings=compose.onNodeWithTag("parameter-appearance").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertEquals("Control must meet the live frame bottom",frame.bottom,control.bottom,1f)
            assertEquals("Quick strip must start at the live frame bottom",frame.bottom,quick.top,1f)
            assertTrue(control.left>=frame.left && control.right<=frame.right && control.top>=frame.top)
            assertTrue(settings.left>=control.left && settings.right<=control.right)
            assertTrue(settings.top>=control.top && settings.bottom<=control.bottom)
            compose.onNodeWithTag("parameter-appearance").assert(hasAnyAncestor(hasTestTag("parameter-control-surface")))
        }
        compose.onNodeWithTag("parameter-ruler").assertIsDisplayed()
        assertBounds()
        compose.onNodeWithTag("parameter-appearance").performClick()
        compose.onNodeWithTag("parameter-style-DIAL").performClick()
        compose.onNodeWithTag("parameter-settings-done").performClick()
        compose.onNodeWithTag("parameter-dial").assertIsDisplayed()
        assertBounds()
        val control=compose.onNodeWithTag("parameter-control-surface").fetchSemanticsNode().boundsInRoot
        val settings=compose.onNodeWithTag("parameter-appearance").fetchSemanticsNode().boundsInRoot
        assertEquals("Dial settings must be horizontally centered",control.center.x,settings.center.x,1f)
    }

    @Test fun editorStyleAndOpacityRestoreWhenRemoteUiIsRecreated() {
        var mounted by mutableStateOf(true)
        compose.setContent { if (mounted) Z8Theme { RemoteCameraContent(
            RemoteUiState(open=true,status=RemoteStatus(parameters=listOf(iso),parametersLoaded=true)),
            RemoteCapabilities(true,true,true,true),{},{}) } }
        compose.onNodeWithTag("quick-ISO").performClick()
        compose.onNodeWithTag("parameter-style-DIAL").assertDoesNotExist()
        compose.onNodeWithTag("parameter-appearance").performClick()
        compose.onNodeWithTag("parameter-style-DIAL").performClick()
        compose.onNodeWithTag("parameter-settings-done").performClick()
        compose.onNodeWithTag("parameter-appearance").performClick()
        compose.onNodeWithTag("parameter-opacity").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(.65f) }
        compose.runOnIdle { mounted=false }
        compose.waitForIdle()
        compose.runOnIdle { mounted=true }
        compose.onNodeWithTag("quick-ISO").performClick()
        compose.onNodeWithTag("parameter-dial").assertIsDisplayed()
        compose.onNodeWithTag("parameter-appearance").performClick()
        compose.onNodeWithText("控件透明度 65%").assertIsDisplayed()
        compose.onNodeWithTag("parameter-settings-done").performClick()
        compose.onNodeWithTag("parameter-opacity").assertDoesNotExist()
    }

    private fun capture(name:String) {
        val directory=System.getProperty("z8.screenshotDir") ?: return
        compose.runOnIdle {
            val view=compose.activity.window.decorView
            val bitmap=android.graphics.Bitmap.createBitmap(view.width,view.height,android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            val file=java.io.File(directory,"v0171-$name.png")
            file.parentFile?.mkdirs()
            file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
        }
    }

    @Test @Config(qualifiers="w640dp-h360dp-xhdpi")
    fun landscapeWithLargeTextCanExpandAndReadLastParameter() {
        val ps=ShootingSetting.entries.filter { it.group==ShootingGroup.FOCUS }.map { ShootingParameter(it,reason="当前连接未读取到此项") }
        val remote=RemoteUiState(open=true,status=RemoteStatus(parameters=ps,parametersLoaded=true,parameterGroup=ShootingGroup.FOCUS))
        compose.setContent {
            val d=LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density,1.5f)) {
                Z8Theme { RemoteCameraContent(remote,RemoteCapabilities(true,true,true,true),{}, {}) }
            }
        }
        compose.onNodeWithTag("remote-parameters").assertIsDisplayed().performClick()
        compose.onNodeWithTag("parameter-expand").performClick()
        compose.onNodeWithTag("parameter-options").performScrollToNode(hasTestTag("parameter-FOCUS_POINT_LOCK"))
        compose.onNodeWithTag("parameter-FOCUS_POINT_LOCK").assertIsDisplayed()
        compose.onNodeWithTag("parameter-options").performScrollToNode(hasTestTag("parameter-help"))
        compose.onNodeWithTag("parameter-help").assertIsDisplayed()
        compose.onNodeWithTag("remote-shutter").assertIsDisplayed()
    }
}
