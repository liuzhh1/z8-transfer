package com.liuzh.z8transfer.ui

import android.Manifest
import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.liuzh.z8transfer.AppState
import com.liuzh.z8transfer.core.CameraPage
import com.liuzh.z8transfer.localphotos.FakeAlbum
import com.liuzh.z8transfer.localphotos.listLocal
import com.liuzh.z8transfer.scoring.*
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h720dp-xhdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LocalGalleryUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private fun openFromPhotos() {
        compose.setContent { Z8Theme { TransferContent(AppState(page = CameraPage.PHOTOS), {}, {}, {}, {}, {}, {}, {}, {}, {}, { null }) } }
        compose.onNodeWithTag("open-local-gallery").performScrollTo().performClick()
        compose.onNodeWithTag("local-gallery").assertExists()
    }
    @Test fun disconnectedEntryNeverReadsMediaBeforeUserGrant() {
        val provider = FakeAlbum().also { it.register(ctx) }
        shadowOf(ctx).denyPermissions(Manifest.permission.READ_MEDIA_IMAGES,Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        openFromPhotos()
        compose.onNodeWithTag("local-grant").assertIsDisplayed()
        compose.onNodeWithText("返回相机照片").performClick()
        compose.onNodeWithTag("local-gallery").assertDoesNotExist()
        assertEquals(0,provider.queries)
    }
    @Test fun pixelShiftIsReachableWithoutCameraOrAlbumGrant() {
        shadowOf(ctx).denyPermissions(Manifest.permission.READ_MEDIA_IMAGES)
        openFromPhotos()
        compose.onNodeWithTag("pixel-shift-open").performClick()
        compose.onNodeWithTag("pixel-shift-pick").assertIsDisplayed()
        compose.onNodeWithText("关闭").performClick()
        compose.onNodeWithTag("local-gallery").assertExists()
    }
    @Test fun toolbarBackUnwindsSelectionBeforeClosingLocalLibrary() {
        FakeAlbum().register(ctx)
        shadowOf(ctx).grantPermissions(Manifest.permission.READ_MEDIA_IMAGES)
        openFromPhotos()
        compose.waitUntil(15000) { compose.onAllNodesWithTag("local-tile-same.JPG").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("选择").performClick()
        compose.onNodeWithText("全选已载入").performClick()
        compose.onNodeWithTag("local-back").assertTextEquals("完成选择").performClick()
        compose.onNodeWithTag("local-gallery").assertExists()
        compose.onNodeWithTag("local-rate-selected").assertDoesNotExist()
        compose.onNodeWithTag("local-back").performClick()
        compose.onNodeWithTag("local-gallery").assertDoesNotExist()
    }

    @Test fun browsePreviewRateOneAndBatchWhileCameraIsDisconnected() {
        val provider = FakeAlbum().also { it.register(ctx) }
        shadowOf(ctx).grantPermissions(Manifest.permission.READ_MEDIA_IMAGES)
        val photos = runBlocking { listLocal(ctx, 2).photos }
        val identity = JSONObject(ctx.assets.open("scoring/nima_model.json").bufferedReader().use { it.readText() }).getString("sha256") + ":" + SCORE_PIPELINE_VERSION
        PhotoScoreStore(ctx,identity,"local-photo-scores.db").use { db ->
            val score = PhotoScore(7.2f,1f,0f,0f,55f,ScoreSource.PREVIEW,720,480,1f,1f,100)
            db.write(photos.associate { it.importKey to score })
        }
        openFromPhotos()
        compose.waitUntil(15000) { compose.onAllNodesWithTag("local-tile-same.JPG").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("local-tile-same.JPG").performClick()
        compose.onNodeWithTag("local-rate-one").performClick()
        compose.waitUntil(15000) { compose.onAllNodesWithText("复用 1",substring=true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("返回相册").performClick()
        compose.onNodeWithText("选择",substring=false).performClick()
        compose.onNodeWithText("全选已载入").performClick()
        compose.onNodeWithTag("local-rate-selected").performClick()
        compose.waitUntil(15000) { compose.onAllNodesWithText("复用 2",substring=true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(0,provider.mutations)
    }
}
