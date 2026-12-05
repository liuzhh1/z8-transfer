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
        compose.onNodeWithTag("quick-ISO").performClick()
        compose.onNodeWithTag("shooting-parameters-panel").assertIsDisplayed()
        compose.onNodeWithTag("parameter-apply").assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithText("返回参数").assertIsDisplayed()
        compose.onNodeWithTag("remote-shutter").assertIsDisplayed()
        compose.onNodeWithTag("parameter-value-200").performScrollTo().performClick()
        compose.waitForIdle()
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
        compose.onNodeWithTag("remote-parameters").performClick()
        compose.onNodeWithTag("parameter-expand").performClick()
        compose.onNodeWithTag("parameter-options").performScrollToNode(hasTestTag("parameter-FOCUS_POINT_LOCK"))
        compose.onNodeWithTag("parameter-FOCUS_POINT_LOCK").assertIsDisplayed()
        compose.onNodeWithTag("parameter-options").performScrollToNode(hasTestTag("parameter-help"))
        compose.onNodeWithTag("parameter-help").assertIsDisplayed()
        compose.onNodeWithTag("remote-shutter").assertIsDisplayed()
    }
}
