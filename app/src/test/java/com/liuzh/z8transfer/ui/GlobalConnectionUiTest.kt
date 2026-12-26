package com.liuzh.z8transfer.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.liuzh.z8transfer.core.ConnectionPolicyStore
import com.liuzh.z8transfer.core.ConnectionPolicy
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w320dp-h640dp-xhdpi",application=Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlobalConnectionUiTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    @Test fun settingsExposeAndPersistRealControllerValuesWithoutChangingTheme() {
        val store=StudioSettingsStore(compose.activity)
        val changes=mutableListOf<Boolean>()
        compose.setContent { StudioSettingsTheme(store,onStartupToggle={changes+=it}) {
            Button(onClick=LocalStudioOpenSettings.current ?: {},modifier=Modifier.testTag("open-settings")) {Text("设置")}
        } }
        compose.onNodeWithTag("open-settings").performClick()
        compose.onNodeWithText("全局设置").assertIsDisplayed()
        compose.onNodeWithTag("global-auto-connect").performScrollTo().assertIsOn().performClick().assertIsOff()
        compose.onNodeWithTag("global-timeout-60").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithTag("global-retries-0").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithTag("studio-settings-done").performClick()
        compose.onNodeWithTag("studio-settings-dialog").assertDoesNotExist()
        assertEquals(ConnectionPolicy(false,60,0),ConnectionPolicyStore(compose.activity).read())
        assertEquals(listOf(false),changes);assertEquals(StudioStyle.AMBER,store.preferences.style)
        compose.onNodeWithTag("open-settings").performClick()
        compose.onNodeWithTag("global-auto-connect").performScrollTo().assertIsOff()
    }
}
