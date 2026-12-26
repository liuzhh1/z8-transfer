package com.liuzh.z8transfer.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.liuzh.z8transfer.AppState
import com.liuzh.z8transfer.core.CameraPage
import com.liuzh.z8transfer.core.CameraPhoto
import com.liuzh.z8transfer.core.PhotoKind
import com.liuzh.z8transfer.scoring.PhotoScoringController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w320dp-h640dp-xhdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoScoringUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var scorer: PhotoScoringController? = null
    private val photo = CameraPhoto("session", "camera", 1, "card", "CF", 1, "DCIM", "A.JPG", 100, 1000, 1000, PhotoKind.JPEG)
    @After fun cleanup() { scorer?.close(); scope.cancel() }

    @Test fun aiEntryDoesNotInitializeUntilClickedAndDoesNotChangeSelection() {
        var enables = 0
        val state = AppState(storageReady = true, cameraName = "Z8", page = CameraPage.PHOTOS,
            photosCurrent = true, photos = listOf(photo), selected = setOf(photo.key))
        compose.setContent { Z8Theme { TransferContent(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, { null },
            onEnableScoring = { enables++ }) } }
        assertEquals(0, enables)
        compose.onNodeWithTag("gallery-ai-scoring").performScrollTo().performClick()
        assertEquals(1, enables)
        compose.onNodeWithTag("photo-tile-${photo.key}").assertIsDisplayed()
        assertEquals(setOf(photo.key), state.selected)
    }

    @Test fun narrowScreenExposesCachedModeAndScoringFilters() {
        val initialized = PhotoScoringController(ApplicationProvider.getApplicationContext(), scope,
            MutableStateFlow(null), { _, _ -> null }, identityOverride = "ui-test")
        scorer = initialized
        var filter by mutableStateOf(ScoreFilter.ALL)
        var order by mutableStateOf(ScoreOrder.ORIGINAL)
        compose.setContent { Z8Theme { PhotoScoringSheet(initialized, listOf(photo), listOf(photo),
            selectionScope = false, enabled = true, filter = filter, order = order,
            onFilter = { filter = it }, onOrder = { order = it }, onDismiss = {}) } }
        compose.onNodeWithTag("score-read-missing").assertIsOff()
        compose.onNodeWithTag("score-start").performScrollTo().assertIsEnabled()
        compose.onNodeWithTag("score-filter-SEVEN").performScrollTo().performClick()
        assertEquals(ScoreFilter.SEVEN, filter)
        compose.onNodeWithTag("score-sort-BEST").performScrollTo().performClick()
        assertEquals(ScoreOrder.BEST, order)
    }
}
