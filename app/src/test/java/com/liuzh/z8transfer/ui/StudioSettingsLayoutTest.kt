package com.liuzh.z8transfer.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w320dp-h568dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioSettingsLayoutTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun appearanceRemainsReachableAndSingleChoiceOnShortScreenAtLargeText() {
        val existingScale = RuntimeEnvironment.getFontScale()
        RuntimeEnvironment.setFontScale(1.8f)
        try {
            val context = compose.activity.applicationContext
            val store = StudioSettingsStore(context)
            store.setAppearance(StudioAppearance.SYSTEM)
            store.setStyle(StudioStyle.AMBER)
            store.hideTip(StudioTip.FTP)
            compose.setContent {
                StudioSettingsTheme(store) {
                    val open = remember { {} }
                    Button(onClick = LocalStudioOpenSettings.current ?: open, modifier = Modifier.testTag("test-open")) {
                        Text("设置")
                    }
                }
            }
            compose.onNodeWithTag("test-open").performClick()
            compose.onNodeWithTag("studio-settings-done").assertIsDisplayed()
            compose.onNodeWithTag("studio-appearance-system").performScrollTo().assertIsSelected()
            val amber = compose.onNodeWithTag("studio-style-amber").performScrollTo().assertIsDisplayed().assertIsSelected()
            amber.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            val density = compose.activity.resources.displayMetrics.density
            val amberBounds = amber.fetchSemanticsNode().boundsInRoot
            org.junit.Assert.assertTrue("Theme row narrower than 48dp", amberBounds.width >= density * 48f - 1f)
            org.junit.Assert.assertTrue("Theme row shorter than 48dp", amberBounds.height >= density * 48f - 1f)
            compose.onNodeWithTag("studio-style-forest").performScrollTo().assertIsDisplayed()
                .assertIsNotSelected().performClick().assertIsSelected()
            compose.onNodeWithTag("studio-style-amber").assertIsNotSelected()
            compose.runOnIdle {
                assertEquals(StudioStyle.FOREST, store.preferences.style)
                assertNotEquals(StudioStyle.AMBER, store.preferences.style)
                assertEquals(setOf(StudioTip.FTP), store.preferences.hiddenTips)
            }
            snapshot()
            compose.onNodeWithTag("studio-tips-reset").performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
            compose.onNodeWithTag("studio-settings-done").assertIsDisplayed().performClick()
            compose.onNodeWithTag("studio-settings-dialog").assertDoesNotExist()
        } finally {
            RuntimeEnvironment.setFontScale(existingScale)
        }
    }

    private fun snapshot() {
        val folder = System.getProperty("z8.screenshotDir") ?: return
        val out = File(folder, "v0191-settings-short-large-type.png").apply { parentFile?.mkdirs() }
        compose.runOnIdle {
            val view = requireNotNull(ShadowDialog.getLatestDialog()?.window?.decorView)
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
