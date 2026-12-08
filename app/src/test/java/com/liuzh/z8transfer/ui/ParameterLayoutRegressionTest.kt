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

    @Test fun enlargedFontAndReducedViewportKeepConfirmationAndNavigationVisible() {
        val actions=mutableListOf<RemoteAction>()
        compose.setContent {
            val d=LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density,1.8f)) {
                Box(Modifier.height(440.dp)) { Z8Theme { RemoteCameraContent(
                    RemoteUiState(open=true,status=RemoteStatus(parameters=listOf(iso),parametersLoaded=true)),
                    RemoteCapabilities(true,true,true,true),{ actions+=it },{}) } }
            }
        }
        compose.onNodeWithTag("quick-ISO").performTouchInput { longClick() }
        compose.onNodeWithTag("shooting-parameters-panel").assertIsDisplayed()
        compose.onNodeWithTag("live-view-frame").assertIsDisplayed()
        compose.onNodeWithTag("parameter-apply").assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithText("收起").assertIsDisplayed()
        compose.onNodeWithTag("remote-shutter").assertIsDisplayed()
        compose.onNodeWithTag("parameter-ruler").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("parameter-value-200").performScrollTo().performClick()
        compose.waitForIdle()
        capture("compact-after-select")
        compose.onNodeWithTag("parameter-apply").assertIsDisplayed().assertIsEnabled().performClick()
        assertEquals(listOf(RemoteAction.SetParameter(ShootingSetting.ISO,200)),actions)
        val root=compose.onNodeWithTag("remote-camera").fetchSemanticsNode().boundsInRoot
        val apply=compose.onNodeWithTag("parameter-apply").fetchSemanticsNode().boundsInRoot
        assertTrue(apply.bottom<=root.bottom)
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

    @Test fun dialAndOpacityStayInsideLiveViewAndWriteOnlyOnConfirmation() {
        compose.activity.getSharedPreferences("parameter-overlay", 0).edit().clear().commit()
        val actions = mutableListOf<RemoteAction>()
        compose.setContent { Z8Theme { RemoteCameraContent(
            RemoteUiState(open = true, status = RemoteStatus(parameters = listOf(iso), parametersLoaded = true)),
            RemoteCapabilities(true,true,true,true), { actions += it }, {}) } }
        compose.onNodeWithTag("quick-ISO").performTouchInput { longClick() }
        compose.onNodeWithTag("parameter-style-DIAL").assertDoesNotExist()
        compose.onNodeWithTag("parameter-appearance").performClick()
        compose.onNodeWithTag("parameter-style-DIAL").performClick()
        compose.onNodeWithTag("parameter-settings-done").performClick()
        compose.onNodeWithTag("parameter-dial").performScrollTo().assertIsDisplayed()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(1f) }
        compose.waitForIdle()
        assertTrue(actions.isEmpty())
        compose.onNodeWithTag("parameter-draft-value").assertTextEquals("200")
        compose.onNodeWithTag("parameter-apply").performClick()
        assertEquals(listOf(RemoteAction.SetParameter(ShootingSetting.ISO, 200)), actions)
        compose.onNodeWithTag("parameter-appearance").performClick()
        compose.onNodeWithTag("parameter-opacity").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(.65f) }
        compose.onNodeWithText("控件透明度 65%").assertIsDisplayed()
        compose.onNodeWithTag("parameter-settings-done").performClick()
        compose.onNodeWithTag("parameter-opacity").assertDoesNotExist()
        compose.onNodeWithTag("parameter-control-surface").assert(SemanticsMatcher.expectValue(
            androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "控件透明度 65%"))
        val frame = compose.onNodeWithTag("parameter-overlay-bounds").fetchSemanticsNode().boundsInRoot
        val panel = compose.onNodeWithTag("shooting-parameters-panel").fetchSemanticsNode().boundsInRoot
        assertTrue(panel.left >= frame.left && panel.right <= frame.right)
        assertTrue(panel.top >= frame.top && panel.bottom <= frame.bottom)
        compose.onNodeWithTag("parameter-appearance").performClick()
        compose.onNodeWithTag("parameter-style-RULER").performClick()
        compose.onNodeWithTag("parameter-settings-done").performClick()
        compose.onNodeWithTag("parameter-ruler").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("parameter-draft-value").assertTextEquals("200")
        compose.activity.getSharedPreferences("parameter-overlay", 0).edit().clear().commit()
    }

    @Test fun dialMovesBeforeCrossingAStop() {
        val actions = mutableListOf<RemoteAction>()
        compose.setContent { Z8Theme { RemoteCameraContent(
            RemoteUiState(open=true,status=RemoteStatus(parameters=listOf(iso),parametersLoaded=true)),
            RemoteCapabilities(true,true,true,true), { actions += it }, {}) } }
        compose.onNodeWithTag("quick-ISO").performTouchInput { longClick() }
        compose.onNodeWithTag("parameter-appearance").performClick()
        compose.onNodeWithTag("parameter-style-DIAL").performClick()
        compose.onNodeWithTag("parameter-settings-done").performClick()
        compose.onNodeWithTag("parameter-dial").performScrollTo()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(1f) }
        compose.waitForIdle()
        compose.onNodeWithTag("parameter-dial").performScrollTo().performTouchInput {
            down(androidx.compose.ui.geometry.Offset(width * .5f, height * .25f))
            moveBy(androidx.compose.ui.geometry.Offset(width * .04f, 0f))
            moveBy(androidx.compose.ui.geometry.Offset(width * .012f, 0f))
        }
        compose.waitForIdle()
        val description = compose.onNodeWithTag("parameter-dial").fetchSemanticsNode().config[
            androidx.compose.ui.semantics.SemanticsProperties.StateDescription]
        val stopAngle = ARC_STOP_RADIANS * 180f / kotlin.math.PI.toFloat()
        val dragAngle = description.substringAfter("盘面角度 ").toFloat()
        assertTrue(dragAngle > stopAngle && dragAngle < stopAngle * 1.5f)
        compose.onNodeWithTag("parameter-draft-value").assertTextEquals("200")
        compose.onNodeWithTag("parameter-apply").assertIsNotEnabled()
        assertTrue(actions.isEmpty())
        compose.onNodeWithTag("parameter-dial").performTouchInput { up() }
        compose.waitForIdle()
        val snapped = compose.onNodeWithTag("parameter-dial").fetchSemanticsNode().config[
            androidx.compose.ui.semantics.SemanticsProperties.StateDescription]
        assertEquals(stopAngle, snapped.substringAfter("盘面角度 ").toFloat(), .01f)
        compose.onNodeWithTag("parameter-apply").assertIsEnabled()
    }

    @Test fun halfCircleTransparencyCompositesOverLiveView() {
        compose.activity.getSharedPreferences("parameter-overlay", 0).edit()
            .putString("style", ParameterEditorStyle.DIAL.name).putFloat("opacity", .35f).commit()
        val frame = android.graphics.Bitmap.createBitmap(720, 1280, android.graphics.Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.rgb(80, 180, 210))
        }
        compose.setContent { Z8Theme { RemoteCameraContent(
            RemoteUiState(open=true, frame=frame, status=RemoteStatus(parameters=listOf(iso), parametersLoaded=true)),
            RemoteCapabilities(true,true,true,true), {}, {}) } }
        compose.onNodeWithTag("quick-ISO").performTouchInput { longClick() }
        compose.onNodeWithTag("parameter-dial").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("remote-shutter").assertIsDisplayed()
        capture("half-circle-transparency")
        val dial = compose.onNodeWithTag("parameter-dial").fetchSemanticsNode().boundsInRoot
        val view = compose.activity.window.decorView
        val screenshot = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnIdle { view.draw(android.graphics.Canvas(screenshot)) }
        // Sample the empty top corner and the arc interior, away from labels and ticks.
        val outside = screenshot.getPixel((dial.left + dial.width * .18f).toInt(), (dial.top + dial.height * .12f).toInt())
        val inside = screenshot.getPixel((dial.left + dial.width * .62f).toInt(), (dial.top + dial.height * .65f).toInt())
        assertTrue(android.graphics.Color.green(outside) > 100)
        assertTrue(android.graphics.Color.green(inside) in 90 until android.graphics.Color.green(outside))
    }

    @Test fun halfCircleWithLargeTextKeepsConfirmationAndShutterVisible() {
        compose.activity.getSharedPreferences("parameter-overlay", 0).edit()
            .putString("style", ParameterEditorStyle.DIAL.name).commit()
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.8f)) {
                Box(Modifier.height(440.dp)) { Z8Theme { RemoteCameraContent(
                    RemoteUiState(open=true, status=RemoteStatus(parameters=listOf(iso), parametersLoaded=true)),
                    RemoteCapabilities(true,true,true,true), {}, {}) } }
            }
        }
        compose.onNodeWithTag("quick-ISO").performTouchInput { longClick() }
        compose.onNodeWithTag("parameter-apply").assertIsDisplayed()
        compose.onNodeWithTag("remote-shutter").assertIsDisplayed()
        compose.onNodeWithTag("parameter-dial").performScrollTo().assertIsDisplayed()
        capture("half-circle-large-text")
    }

    @Test fun dialDragUsesRealTouchAndSendsOnlyConfirmedValue() {
        val actions=mutableListOf<RemoteAction>()
        compose.setContent { Z8Theme { RemoteCameraContent(
            RemoteUiState(open=true,status=RemoteStatus(parameters=listOf(iso),parametersLoaded=true)),
            RemoteCapabilities(true,true,true,true),{actions+=it},{}) } }
        compose.onNodeWithTag("quick-ISO").performTouchInput { longClick() }
        compose.onNodeWithTag("parameter-style-DIAL").assertDoesNotExist()
        compose.onNodeWithTag("parameter-appearance").performClick()
        compose.onNodeWithTag("parameter-style-DIAL").performClick()
        compose.onNodeWithTag("parameter-settings-done").performClick()
        compose.onNodeWithTag("parameter-dial").performScrollTo().performTouchInput {
            swipe(androidx.compose.ui.geometry.Offset(width * .25f, height * .3f),
                androidx.compose.ui.geometry.Offset(width * .8f, height * .3f), durationMillis=350)
        }
        compose.onNodeWithTag("parameter-draft-value").assertTextEquals("400")
        assertTrue(actions.isEmpty())
        compose.onNodeWithTag("parameter-apply").assertIsEnabled().performClick()
        assertEquals(listOf(RemoteAction.SetParameter(ShootingSetting.ISO,400)),actions)
    }

    @Test fun editorStyleAndOpacityRestoreWhenRemoteUiIsRecreated() {
        var mounted by mutableStateOf(true)
        compose.setContent { if (mounted) Z8Theme { RemoteCameraContent(
            RemoteUiState(open=true,status=RemoteStatus(parameters=listOf(iso),parametersLoaded=true)),
            RemoteCapabilities(true,true,true,true),{},{}) } }
        compose.onNodeWithTag("quick-ISO").performTouchInput { longClick() }
        compose.onNodeWithTag("parameter-style-DIAL").assertDoesNotExist()
        compose.onNodeWithTag("parameter-appearance").performClick()
        compose.onNodeWithTag("parameter-style-DIAL").performClick()
        compose.onNodeWithTag("parameter-settings-done").performClick()
        compose.onNodeWithTag("parameter-appearance").performClick()
        compose.onNodeWithTag("parameter-opacity").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(.65f) }
        compose.runOnIdle { mounted=false }
        compose.waitForIdle()
        compose.runOnIdle { mounted=true }
        compose.onNodeWithTag("quick-ISO").performTouchInput { longClick() }
        compose.onNodeWithTag("parameter-dial").performScrollTo().assertIsDisplayed()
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
