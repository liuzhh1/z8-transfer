package com.liuzh.z8transfer.ftp

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import android.graphics.Bitmap
import android.graphics.Canvas
import com.liuzh.z8transfer.Z8Application
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xhdpi", application = Z8Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FtpScreenTest {
    @get:Rule val compose = createAndroidComposeRule<FtpActivity>()

    @Test fun receiverActionRemainsVisibleWhileEditingScrolledSettings() {
        compose.onNodeWithText("启动 FTP 收片").assertIsDisplayed()
        System.getProperty("z8.screenshotDir")?.let { saveScreenshot(File(it, "v0191-ftp-default.png")) }
        compose.onNodeWithText("端口（1024–65535）").performScrollTo().performTextReplacement("0")
        compose.onNodeWithText("启动 FTP 收片").assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithText("先填写有效端口（1024–65535），再启动收片").assertIsDisplayed()
        compose.onNodeWithText("保存位置").performScrollTo()
        compose.onNodeWithText("启动 FTP 收片").assertIsDisplayed()
        saveScreenshot(File("build/screenshots/v011-ftp.png"))
    }

    private fun saveScreenshot(output: File) {
        output.parentFile?.mkdirs()
        compose.runOnIdle {
            val view = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            output.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
