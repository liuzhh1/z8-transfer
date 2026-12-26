package com.liuzh.z8transfer.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.liuzh.z8transfer.RemoteUiState
import com.liuzh.z8transfer.core.*
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DialReadoutTransparencyTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun dialReadoutAndSettingsRemainUsableInLightAndDarkThemes() {
        var dark by mutableStateOf(false)
        val actions = mutableListOf<RemoteAction>()
        val iso = ShootingParameter(ShootingSetting.ISO,
            DeviceProperty(0x500f, 4, true, 1250, listOf(800, 1000, 1250, 1600, 2000)))
        val frame = Bitmap.createBitmap(852, 393, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(frame)
        canvas.drawColor(Color.rgb(70, 128, 160))
        val paint = Paint().apply { color = Color.rgb(105, 157, 165) }
        repeat(17) { n -> canvas.drawRect(n * 52f, (n % 3) * 7f, n * 52f + 18f, 393f, paint) }
        compose.activity.getSharedPreferences("parameter-overlay", 0).edit().clear().commit()
        compose.setContent {
            Z8Theme(darkTheme = dark) {
                RemoteCameraContent(RemoteUiState(open = true, frame = frame, frameNumber = 1,
                    status = RemoteStatus(live = true, parameters = listOf(iso), parametersLoaded = true)),
                    RemoteCapabilities(true, true, true, true), { actions.add(it) }, {})
            }
        }
        compose.onNodeWithTag("quick-ISO").performClick()
        compose.onNodeWithTag("parameter-ruler").assertIsDisplayed()
        compose.onNodeWithTag("parameter-appearance").performClick()
        compose.onNodeWithTag("parameter-style-DIAL").performClick()
        compose.onNodeWithTag("parameter-settings-done").performClick()
        for (theme in listOf(false, true)) {
            compose.runOnIdle { dark = theme }
            compose.onNodeWithTag("parameter-dial").assertIsDisplayed()
            compose.onNodeWithTag("parameter-draft-value").assertTextEquals("1250")
            assertTrue(compose.onAllNodesWithText("ISO").fetchSemanticsNodes().isNotEmpty())
            compose.onNodeWithText("当前机身档位").assertIsDisplayed()
            compose.onNodeWithTag("parameter-appearance").assertIsDisplayed().assertHasClickAction()
            capture(if (theme) "dark" else "light")
            compose.onNodeWithTag("parameter-appearance").performClick()
            compose.onNodeWithTag("parameter-control-settings").assertIsDisplayed()
            compose.onNodeWithTag("parameter-settings-done").performClick()
        }
        assertTrue(actions.isEmpty())
    }

    private fun capture(name: String) {
        val directory = System.getProperty("z8.screenshotDir") ?: return
        compose.runOnIdle {
            val view = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            java.io.File(directory, "iso-dial-$name.png").also { f ->
                f.parentFile?.mkdirs()
                f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }
}
