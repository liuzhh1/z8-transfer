package com.liuzh.z8transfer.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.liuzh.z8transfer.core.CameraPhoto
import com.liuzh.z8transfer.core.PhotoKind
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w360dp-h720dp-xhdpi",application=Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReviewEntryTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    private val photo=CameraPhoto("session","camera",1,"card","CF",1,"DCIM","A.JPG",100,1000,1000,PhotoKind.JPEG)
    @Test fun cameraViewerLeadsToMaskManualSubjectPixelPatchCropAndBack(){
        val bitmap=Bitmap.createBitmap(300,200,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.WHITE)}
        compose.setContent{Z8Theme{PreviewScoreControls(photo,bitmap,null,true,{_,_->})}}
        compose.onNodeWithTag("review-sheet").assertDoesNotExist()
        compose.onNodeWithTag("camera-review").performClick()
        compose.waitUntil(20000){compose.onAllNodesWithTag("review-tone").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("review-tone").performScrollTo().performClick()
        compose.onNodeWithTag("review-image").performScrollTo().performTouchInput{click(center)}
        compose.onNodeWithText("当前检查：手选主体").assertExists()
        compose.onNodeWithTag("review-inspect").performScrollTo().performClick()
        compose.waitUntil(10000){compose.onAllNodesWithText("预览像素 1:1",substring=true).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("review-crop-4:5").performScrollTo().performClick()
        compose.onNodeWithTag("review-compare").performScrollTo().performClick()
        compose.onNodeWithText("返回照片").performClick()
        compose.onNodeWithTag("review-sheet").assertDoesNotExist()
        assertEquals(Color.WHITE,bitmap.getPixel(150,100))
    }
    @Test fun localPhotoIsReadOnlyAndUnavailablePreviewIsDisabled(){
        val bmp=Bitmap.createBitmap(150,150,Bitmap.Config.ARGB_8888)
        var openBitmap by androidx.compose.runtime.mutableStateOf<Bitmap?>(null)
        compose.setContent{Z8Theme{ReviewEntry(photo,openBitmap,true,true,"6.8")}}
        compose.onNodeWithTag("local-review").assertIsNotEnabled()
        compose.runOnIdle{openBitmap=bmp}
        compose.onNodeWithTag("local-review").performClick()
        compose.onNodeWithText("已有美学分 6.8 / 10").assertExists()
        compose.runOnIdle{openBitmap=null}
        compose.onNodeWithTag("review-sheet").assertDoesNotExist()
    }
}