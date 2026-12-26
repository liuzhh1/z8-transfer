package com.liuzh.z8transfer.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.liuzh.z8transfer.RemoteUiState
import com.liuzh.z8transfer.core.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RemoteReadbackInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun onlyMatchingNewReadbackCanConfirmTheWrite() {
        fun iso(current: Long) = ShootingParameter(ShootingSetting.ISO,
            DeviceProperty(0x500f, 4, true, current, listOf(100L, 200L, 400L)))
        val actions = mutableListOf<RemoteAction>()
        val starting = RemoteStatus(parameters = listOf(iso(100)), parametersLoaded = true)
        var remote by mutableStateOf(RemoteUiState(open = true, status = starting))
        compose.setContent {
            Z8Theme {
                RemoteCameraContent(remote, RemoteCapabilities(true, true, true, true), { actions += it }, {})
            }
        }
        compose.onNodeWithTag("quick-ISO").performClick()
        val label = compose.onNodeWithTag("parameter-write-feedback")
        label.assertTextEquals("当前机身档位")
        compose.onNodeWithTag("parameter-value-200").performClick()
        label.assertTextEquals("尚未校验机身回读")
        compose.runOnIdle { remote = remote.copy(status = starting.copy(busy = true)) }
        label.assertTextEquals("写入中 · 等待机身回读")
        val confirmation = "${ShootingSetting.ISO.title}已由相机确认"
        compose.runOnIdle { remote = remote.copy(status = starting.copy(message = confirmation)) }
        label.assertTextEquals("尚未校验机身回读")
        compose.runOnIdle { remote = remote.copy(status = starting.copy(message = confirmation, parameters = listOf(iso(200)))) }
        label.assertTextEquals("机身回读匹配")
        compose.runOnIdle { remote = remote.copy(status = starting.copy(error = "相机拒绝设置")) }
        label.assertTextEquals("相机未确认修改")
        compose.onNodeWithTag("parameter-draft-value").assertTextEquals("100")
        assertEquals(listOf(RemoteAction.SetParameter(ShootingSetting.ISO, 200)), actions)
    }

    @Test fun staleAndPausedFramesDoNotShowRealtimeLabels() {
        val frame = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888)
        var remote by mutableStateOf(RemoteUiState(open = true, frame = frame,
            receivedAt = -20000, fps = 8.0, status = RemoteStatus(live = true, message = "实时画面传输中")))
        compose.setContent { Z8Theme { RemoteCameraContent(remote, RemoteCapabilities(true, true, true, true), {}, {}) } }
        compose.onNodeWithTag("remote-live-state").assertTextEquals("画面停止更新")
        compose.onNodeWithText("实时画面传输中").assertDoesNotExist()
        compose.runOnIdle { remote = remote.copy(status = remote.status.copy(live = false, message = "实时取景已暂停")) }
        compose.onNodeWithTag("remote-live-state").assertTextEquals("取景暂停")
        compose.onNodeWithText("实时取景已暂停").assertDoesNotExist()
    }
}
