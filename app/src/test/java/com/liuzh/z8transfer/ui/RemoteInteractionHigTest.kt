package com.liuzh.z8transfer.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.liuzh.z8transfer.RemoteUiState
import com.liuzh.z8transfer.core.*
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xhdpi")
class RemoteInteractionHigTest {
    @get:Rule val compose = createComposeRule()

    @Test fun monitorOptionsDoNotSendCameraCommandsAndKeepThePreviewMounted() {
        val actions = mutableListOf<RemoteAction>()
        compose.setContent {
            Z8Theme {
                RemoteCameraContent(RemoteUiState(open = true, status = RemoteStatus(live = true)),
                    RemoteCapabilities(true, true, true, true), { actions.add(it) }, {})
            }
        }
        compose.onNodeWithTag("monitor-settings").performClick()
        compose.onNodeWithTag("monitor-options").assertIsDisplayed()
        compose.onNodeWithTag("live-view-frame").assertIsDisplayed()
        compose.onNodeWithTag("histogram-rgb").assertIsOff().performClick().assertIsOn()
        compose.onNodeWithText("完成").performClick()
        compose.onNodeWithTag("monitor-options").assertDoesNotExist()
        compose.onNodeWithTag("monitor-settings").performClick()
        compose.onNodeWithTag("histogram-rgb").assertIsOn()
        assertTrue(actions.isEmpty())
    }
}
