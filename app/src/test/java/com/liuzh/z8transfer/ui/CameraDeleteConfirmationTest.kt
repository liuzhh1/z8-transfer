package com.liuzh.z8transfer.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.liuzh.z8transfer.core.CameraPhoto
import com.liuzh.z8transfer.core.DeletionPlan
import com.liuzh.z8transfer.core.PhotoKind
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xhdpi")
class CameraDeleteConfirmationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun photo(id: Int, extension: String, kind: PhotoKind) = CameraPhoto(
        "session", "camera", 1, "card", "CFexpress", id,
        "DCIM/100NZ_8", "DSC_0001.$extension", 12_582_912L, 1_793_930_400_000L, 1_793_930_400_000L, kind,
    )
    private val raw = photo(1, "NEF", PhotoKind.RAW)
    private val jpeg = photo(2, "JPG", PhotoKind.JPEG)

    @Test fun cancelAndSystemBackNeverSubmit() {
        var show by mutableStateOf(true)
        var closed = 0
        var submitted = 0
        compose.setContent {
            Z8Theme {
                if (show) DeleteConfirmation(DeletionPlan(raw.sessionId, listOf(raw)), true,
                    onClose = { closed++; show = false }, onConfirm = { submitted++ })
            }
        }
        compose.onNodeWithContentDescription("确认永久删除相机原文件").performClick()
        compose.onNodeWithTag("camera-delete-cancel").performClick()
        compose.onNodeWithTag("camera-delete-dialog").assertDoesNotExist()
        compose.runOnIdle { show = true }
        compose.onNodeWithTag("camera-delete-dialog").assertIsDisplayed()
        compose.runOnIdle { checkNotNull(ShadowDialog.getLatestDialog()).onBackPressed() }
        compose.onNodeWithTag("camera-delete-dialog").assertDoesNotExist()
        compose.runOnIdle { assertEquals(2, closed); assertEquals(0, submitted) }
    }

    @Test fun pairedFilesRequireFreshConsentAndCommitOnce() {
        val calls = mutableListOf<List<CameraPhoto>>()
        compose.setContent {
            Z8Theme {
                DeleteConfirmation(DeletionPlan(raw.sessionId, listOf(raw)), true, {}, {},
                    companions = listOf(jpeg), onConfirmFiles = { calls += it })
            }
        }
        val ack = compose.onNodeWithContentDescription("确认永久删除相机原文件")
        val pair = compose.onNodeWithContentDescription("同时删除同名 JPEG")
        val commit = compose.onNodeWithTag("camera-delete-commit")
        pair.assertIsOff()
        commit.assertIsNotEnabled()
        ack.performClick()
        pair.performClick().assertIsOn()
        ack.assertIsOff()
        compose.onNodeWithText(jpeg.name).assertIsDisplayed()
        compose.onNodeWithText("永久删除 2 个文件").assertIsNotEnabled()
        ack.performClick()
        commit.assertIsEnabled().performClick()
        commit.assertIsNotEnabled()
        compose.runOnIdle { assertEquals(listOf(listOf(raw, jpeg)), calls) }
    }
}
