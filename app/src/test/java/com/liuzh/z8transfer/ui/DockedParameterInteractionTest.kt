package com.liuzh.z8transfer.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DockedParameterInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val iso = ShootingParameter(ShootingSetting.ISO, DeviceProperty(0x500f, 4, true, 100, listOf(100, 200, 400)))
    private val aperture = ShootingParameter(ShootingSetting.APERTURE, DeviceProperty(0x5007, 4, true, 560, listOf(400, 560, 800)))
    private val capabilities = RemoteCapabilities(true, true, true, true)

    @Before fun preferDial() {
        compose.activity.getSharedPreferences("parameter-overlay", 0).edit().clear()
            .putString("style", ParameterEditorStyle.DIAL.name).commit()
    }

    private fun bounds(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
    private fun assertFixed(before: Rect, tag: String) {
        val after = bounds(tag)
        assertEquals(before.left, after.left, .1f)
        assertEquals(before.top, after.top, .1f)
        assertEquals(before.right, after.right, .1f)
        assertEquals(before.bottom, after.bottom, .1f)
    }

    @Test fun onlyLongPressOpensBottomDockAndQuickControlsNeverMove() {
        val actions = mutableListOf<RemoteAction>()
        compose.setContent { Z8Theme { RemoteCameraContent(
            RemoteUiState(open = true, status = RemoteStatus(parameters = listOf(iso, aperture), parametersLoaded = true)),
            capabilities, { actions += it }, {}) } }
        val frame = bounds("live-view-frame")
        val strip = bounds("quick-parameters")
        val shutter = bounds("remote-shutter")
        compose.onNodeWithTag("quick-ISO").performClick()
        compose.onNodeWithTag("shooting-parameters-panel").assertDoesNotExist()
        compose.onNodeWithTag("quick-ISO").performTouchInput { longClick() }
        compose.onNodeWithTag("parameter-dial").assertIsDisplayed()
        assertEquals(strip.top, bounds("shooting-parameters-panel").bottom, 1f)
        assertTrue(bounds("parameter-dial").center.y > bounds("parameter-overlay-bounds").center.y)
        for (setting in listOf("MODE", "SHUTTER", "APERTURE", "ISO", "EXPOSURE")) {
            compose.onNodeWithTag("quick-$setting").assertIsDisplayed()
        }
        assertFixed(frame, "live-view-frame")
        assertFixed(strip, "quick-parameters")
        assertFixed(shutter, "remote-shutter")
        compose.onNodeWithTag("quick-APERTURE").performTouchInput { longClick() }
        compose.onNodeWithTag("parameter-panel-title").assertTextEquals("光圈")
        compose.onNodeWithTag("parameter-draft-value").assertTextEquals("f/5.6")
        assertFixed(frame, "live-view-frame")
        assertFixed(strip, "quick-parameters")
        compose.onNodeWithTag("quick-APERTURE").performTouchInput { longClick() }
        compose.onNodeWithTag("shooting-parameters-panel").assertDoesNotExist()
        assertFixed(shutter, "remote-shutter")
        assertTrue(actions.isEmpty())
    }

    @Test fun enterAndExitContinueAcrossNewFramesWithoutMovingTheViewfinder() {
        var remote by mutableStateOf(RemoteUiState(open = true,
            status = RemoteStatus(parameters = listOf(iso), parametersLoaded = true)))
        compose.setContent { Z8Theme { RemoteCameraContent(remote, capabilities, {}, {}) } }
        val frame = bounds("live-view-frame")
        val strip = bounds("quick-parameters")
        val shutter = bounds("remote-shutter")
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("quick-ISO").performTouchInput { longClick() }
        repeat(5) { number ->
            compose.runOnIdle { remote = remote.copy(frameNumber = number.toLong() + 1) }
            compose.mainClock.advanceTimeBy(32)
            assertFixed(frame, "live-view-frame")
            assertFixed(strip, "quick-parameters")
            assertFixed(shutter, "remote-shutter")
        }
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithTag("parameter-dial").assertIsDisplayed()
        compose.onNodeWithTag("parameter-close").performClick()
        compose.mainClock.advanceTimeBy(32)
        compose.onNodeWithTag("shooting-parameters-panel").assertExists()
        assertFixed(frame, "live-view-frame")
        assertFixed(strip, "quick-parameters")
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithTag("shooting-parameters-panel").assertDoesNotExist()
        assertFixed(shutter, "remote-shutter")
        compose.mainClock.autoAdvance = true
    }

    @Test fun commonParameterCachedInAnotherGroupOpensImmediatelyAndStillRequiresConfirmation() {
        val actions = mutableListOf<RemoteAction>()
        compose.setContent { Z8Theme { RemoteCameraContent(
            RemoteUiState(open = true, status = RemoteStatus(parameterGroup = ShootingGroup.FOCUS,
                parameters = emptyList(), quickParameters = listOf(iso), parametersLoaded = true)),
            capabilities, { actions += it }, {}) } }
        compose.onNodeWithTag("quick-ISO").performTouchInput { longClick() }
        assertEquals(listOf(RemoteAction.ReadParameters), actions)
        compose.onNodeWithTag("parameter-draft-value").assertTextEquals("100")
        compose.onNodeWithTag("parameter-dial").performSemanticsAction(
            androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(1f) }
        assertEquals(listOf(RemoteAction.ReadParameters), actions)
        compose.onNodeWithTag("parameter-apply").performClick()
        assertEquals(RemoteAction.SetParameter(ShootingSetting.ISO, 200), actions.last())
    }
}
