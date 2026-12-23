package com.liuzh.z8transfer.ftp

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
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
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xhdpi", application = FtpScreenTestApplication::class)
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

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun overviewShowsSetupWithoutExposingPasswordInCompactLayout() {
        compose.onNodeWithTag("ftp-receiver-overview").assertIsDisplayed()
        compose.onNodeWithText("准备 FTP 收片").assertIsDisplayed()
        compose.onNodeWithText("端口  2121").assertIsDisplayed()
        compose.onNodeWithTag("ftp-visible-password").assertDoesNotExist()
    }

    @Test fun passwordOnlyShowsAfterExplicitActionAndCanBeHidden() {
        compose.onNodeWithTag("ftp-visible-password").assertDoesNotExist()
        compose.onNodeWithText("显示密码").performScrollTo().performClick()
        compose.onNodeWithTag("ftp-visible-password").assertIsDisplayed()
        compose.onNodeWithText("隐藏密码").performClick()
        compose.onNodeWithTag("ftp-visible-password").assertDoesNotExist()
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

class FtpScreenTestApplication : Z8Application() {
    override fun onCreate() {
        super.onCreate()
        check(acceptPrivacy())
        // A synthetic test-only password is used if visibility changes; screenshots never reveal it.
        getSharedPreferences("ftp-receiver", MODE_PRIVATE).edit().putString("password", "0000012121").commit()
    }
}
