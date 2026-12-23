package com.liuzh.z8transfer.ui

import android.content.Context
import android.content.Intent
import android.app.Service
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.liuzh.z8transfer.MainActivity
import com.liuzh.z8transfer.Z8Application
import com.liuzh.z8transfer.ftp.FtpReceiverService
import com.liuzh.z8transfer.transfer.TransferService
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xhdpi", application = Z8Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PrivacyGateTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun firstRefusalDoesNotInitializeCameraAndWithdrawalPreservesLocalConfiguration() {
        val app = compose.activity.application as Z8Application
        compose.onNodeWithTag("privacy-accept").assertIsDisplayed()
        compose.onNodeWithTag("privacy-reject").assertIsDisplayed().performClick()
        compose.onNodeWithTag("privacy-review").assertIsDisplayed()
        compose.onNodeWithTag("studio-settings").assertDoesNotExist()
        compose.runOnIdle {
            assertFalse(app.privacyAccepted)
            assertFalse(app.hasInitializedController)
            assertFalse(PrivacyConsentStore(app).accepted.value)
            assertTrue(PrivacyConsentStore(app).declined)
            assertFalse(app.hasInitializedController)
            app.getSharedPreferences("studio_preferences_v1", Context.MODE_PRIVATE)
                .edit().putString("appearance", "DARK").commit()
        }
        compose.onNodeWithTag("privacy-review").performClick()
        compose.onNodeWithTag("privacy-accept").performClick()
        compose.onNodeWithTag("studio-settings").assertIsDisplayed()
        compose.runOnIdle {
            assertTrue(app.privacyAccepted)
            assertTrue(app.hasInitializedController)
            assertTrue(PrivacyConsentStore(app).accepted.value)
        }
        compose.onNodeWithTag("studio-settings").performClick()
        compose.onNodeWithTag("privacy-settings-policy").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("privacy-settings-permissions").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("privacy-settings-withdraw").performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithTag("privacy-withdraw-confirm").performClick()
        compose.onNodeWithTag("privacy-review").assertIsDisplayed()
        compose.onNodeWithTag("studio-settings").assertDoesNotExist()
        compose.runOnIdle {
            assertFalse(app.privacyAccepted)
            assertFalse(PrivacyConsentStore(app).accepted.value)
            assertTrue(PrivacyConsentStore(app).declined)
            assertEquals("DARK", app.getSharedPreferences("studio_preferences_v1", Context.MODE_PRIVATE)
                .getString("appearance", null))
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Z8Application::class)
class PrivacyConsentStoreTest {
    @Test fun onlyCurrentPolicyRevisionIsAcceptedAndStored() {
        val app = RuntimeEnvironment.getApplication() as Z8Application
        assertFalse(app.privacyAccepted)
        assertFalse(app.hasInitializedController)
        app.getSharedPreferences("privacy_consent", Context.MODE_PRIVATE)
            .edit().putInt("accepted_revision", PrivacyConsentStore.POLICY_REVISION - 1).commit()
        val store = PrivacyConsentStore(app)
        assertFalse(store.accepted.value)
        assertTrue(store.accept())
        assertTrue(PrivacyConsentStore(app).accepted.value)
        assertTrue(store.withdraw())
        assertFalse(PrivacyConsentStore(app).accepted.value)
        assertFalse(app.hasInitializedController)
    }

    @Test fun serviceEntryCannotInitializeCameraBeforeConsent() {
        val app = RuntimeEnvironment.getApplication() as Z8Application
        val transfer = Robolectric.buildService(TransferService::class.java).create()
        assertEquals(Service.START_NOT_STICKY, transfer.get().onStartCommand(
            Intent(app, TransferService::class.java), 0, 1))
        transfer.destroy()
        val ftp = Robolectric.buildService(FtpReceiverService::class.java).create()
        assertEquals(Service.START_NOT_STICKY, ftp.get().onStartCommand(
            Intent(app, FtpReceiverService::class.java), 0, 2))
        ftp.destroy()
        assertFalse(app.privacyAccepted)
        assertFalse(app.hasInitializedController)
    }
}
