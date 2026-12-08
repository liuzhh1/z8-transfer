package com.liuzh.z8transfer.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.liuzh.z8transfer.RemoteUiState
import com.liuzh.z8transfer.core.LiveViewGeometry
import com.liuzh.z8transfer.core.LiveViewInfo
import com.liuzh.z8transfer.core.RemoteCapabilities
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w852dp-h393dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MonitorLayoutTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val aids = listOf("monitor-zebra", "monitor-overlay", "monitor-histogram")

    private fun frame(number: Long, width: Int = 16, info: LiveViewInfo? = null) = MonitorFrame(
        Bitmap.createBitmap(width, 16, Bitmap.Config.ARGB_8888), number, number * 100, info)

    private fun waitForAid(tag: String) {
        compose.waitUntil(5000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun pausingClearsAnalysisAndResumingWaitsForANewResult() {
        val first = frame(1)
        val second = frame(2)
        val gate = CompletableDeferred<Unit>()
        val analyze: suspend (MonitorFrame, MonitorOptions) -> PreviewAnalysis = { source, options ->
            if (source === second) gate.await()
            analyzePreview(source, options)
        }
        var incoming by mutableStateOf(first)
        var fresh by mutableStateOf(true)
        compose.setContent { Z8Theme {
            LiveViewMonitor(incoming, true, true, true, true, fresh = fresh, now = 200, analyze = analyze)
        } }
        waitForAid("monitor-zebra")
        compose.runOnIdle { fresh = false }
        aids.forEach { compose.onNodeWithTag(it).assertDoesNotExist() }
        compose.onNodeWithContentDescription("相机实时取景").assertIsDisplayed()
        compose.onNodeWithTag("monitor-grid").assertIsDisplayed()
        compose.runOnIdle { incoming = second; fresh = true }
        aids.forEach { compose.onNodeWithTag(it).assertDoesNotExist() }
        gate.complete(Unit)
        waitForAid("monitor-zebra")
    }

    @Test fun linkedSpatialLayersAndGridRemainVisibleUntilTheNextFrameIsAnalyzed() {
        val geometry = LiveViewGeometry(16, 16, 16, 16, 16, 16, 8, 8)
        val first = frame(1, info = LiveViewInfo(geometry))
        val second = frame(2, info = LiveViewInfo(geometry))
        val gate = CompletableDeferred<Unit>()
        val analyze: suspend (MonitorFrame, MonitorOptions) -> PreviewAnalysis = { source, options ->
            if (source === second) gate.await()
            analyzePreview(source, options)
        }
        var incoming by mutableStateOf(first)
        val shown = AtomicReference<MonitorFrame>()
        compose.setContent { Z8Theme {
            LiveViewMonitor(incoming, true, true, true, true, fresh = true, now = 200, analyze = analyze) { frame ->
                SideEffect { shown.set(frame) }
            }
        } }
        waitForAid("monitor-zebra")
        compose.runOnIdle { incoming = second }
        (aids + "monitor-grid").forEach { compose.onNodeWithTag(it).assertIsDisplayed() }
        assertSame(first, shown.get())
        gate.complete(Unit)
        compose.waitUntil(5000) { shown.get() === second }
        (aids + "monitor-grid").forEach { compose.onNodeWithTag(it).assertIsDisplayed() }
    }

    @Test fun histogramAloneKeepsItsSampleWhileThePreviewAdvances() {
        val first = frame(1)
        val second = frame(2)
        val gate = CompletableDeferred<Unit>()
        val analyze: suspend (MonitorFrame, MonitorOptions) -> PreviewAnalysis = { source, options ->
            if (source === second) gate.await()
            analyzePreview(source, options)
        }
        var incoming by mutableStateOf(first)
        var now by mutableLongStateOf(first.receivedAt)
        var shown: MonitorFrame? = null
        compose.setContent { Z8Theme {
            LiveViewMonitor(incoming, true, false, false, true, fresh = true, now = now, analyze = analyze) { frame ->
                SideEffect { shown = frame }
            }
        } }
        waitForAid("monitor-histogram")
        compose.runOnIdle { incoming = second; now = second.receivedAt }
        compose.onNodeWithTag("monitor-histogram").assertIsDisplayed()
        compose.onNodeWithTag("monitor-grid").assertIsDisplayed()
        compose.runOnIdle { assertSame(second, shown) }
        compose.runOnIdle { now = first.receivedAt + 2500 }
        compose.onNodeWithTag("monitor-histogram").assertDoesNotExist()
        compose.onNodeWithTag("monitor-grid").assertIsDisplayed()
        gate.complete(Unit)
    }

    @Test fun failedAnalysisKeepsTheLastPairUntilItWouldDelayThePreview() {
        val first = frame(1)
        val failed = frame(2)
        val later = frame(7)
        val waiting = CompletableDeferred<Unit>()
        val failedAttempt = CompletableDeferred<Unit>()
        val analyze: suspend (MonitorFrame, MonitorOptions) -> PreviewAnalysis = { source, options ->
            if (source === failed) {
                failedAttempt.complete(Unit)
                error("Test analysis failure")
            }
            if (source === later) waiting.await()
            analyzePreview(source, options)
        }
        var incoming by mutableStateOf(first)
        var now by mutableLongStateOf(first.receivedAt)
        val shown = AtomicReference<MonitorFrame>()
        compose.setContent { Z8Theme {
            LiveViewMonitor(incoming, true, true, true, true, fresh = true, now = now, analyze = analyze) { frame ->
                SideEffect { shown.set(frame) }
            }
        } }
        waitForAid("monitor-zebra")
        compose.runOnIdle { incoming = failed; now = failed.receivedAt }
        compose.waitUntil(5000) { compose.runOnIdle { failedAttempt.isCompleted } }
        (aids + "monitor-grid").forEach { compose.onNodeWithTag(it).assertIsDisplayed() }
        assertSame(first, shown.get())

        compose.runOnIdle { incoming = later; now = later.receivedAt }
        compose.onNodeWithTag("monitor-zebra").assertDoesNotExist()
        compose.onNodeWithTag("monitor-overlay").assertDoesNotExist()
        compose.onNodeWithTag("monitor-histogram").assertIsDisplayed()
        compose.onNodeWithTag("monitor-grid").assertIsDisplayed()
        assertSame(later, shown.get())
        compose.runOnIdle { now = 2600 }
        compose.onNodeWithTag("monitor-histogram").assertDoesNotExist()
        waiting.complete(Unit)
    }

    @Test fun changingGeometryOrDisablingAnAidDiscardsIncompatibleLayers() {
        val geometry = LiveViewGeometry(16, 16, 16, 16, 16, 16, 8, 8)
        val first = frame(1, info = LiveViewInfo(geometry))
        val second = frame(2, info = LiveViewInfo(geometry.copy(rotation = 90)))
        val gate = CompletableDeferred<Unit>()
        val analyze: suspend (MonitorFrame, MonitorOptions) -> PreviewAnalysis = { source, options ->
            if (source === second) gate.await()
            analyzePreview(source, options)
        }
        var incoming by mutableStateOf(first)
        var zebra by mutableStateOf(true)
        var shown: MonitorFrame? = null
        compose.setContent { Z8Theme {
            LiveViewMonitor(incoming, true, zebra, true, true, fresh = true, now = 200, analyze = analyze) { frame ->
                SideEffect { shown = frame }
            }
        } }
        waitForAid("monitor-zebra")
        compose.runOnIdle { incoming = second }
        aids.forEach { compose.onNodeWithTag(it).assertDoesNotExist() }
        compose.onNodeWithTag("monitor-grid").assertIsDisplayed()
        compose.runOnIdle { assertSame(second, shown) }
        gate.complete(Unit)
        waitForAid("monitor-zebra")
        compose.runOnIdle { zebra = false }
        compose.onNodeWithTag("monitor-zebra").assertDoesNotExist()
        waitForAid("monitor-overlay")
    }

    @Test fun landscapeKeepsImageAndShutterVisibleWhenOpeningParameters() {
        val bitmap = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888)
        compose.setContent { Z8Theme { RemoteCameraContent(RemoteUiState(open = true, frame = bitmap),
            RemoteCapabilities(true, true, true, true), {}, {}) } }
        compose.onNodeWithContentDescription("相机实时取景").assertIsDisplayed()
        compose.onNodeWithTag("remote-shutter").assertIsDisplayed()
        assertTrue(compose.onNodeWithTag("live-view-frame").fetchSemanticsNode().boundsInRoot.height > 80)
        compose.onNodeWithTag("remote-parameters").assertIsDisplayed().performClick()
        compose.onNodeWithTag("shooting-parameters-panel").assertIsDisplayed()
        compose.onNodeWithContentDescription("相机实时取景").assertIsDisplayed()
        compose.onNodeWithTag("remote-shutter").assertIsDisplayed()
        assertTrue(compose.onNodeWithTag("live-view-frame").fetchSemanticsNode().boundsInRoot.height > 40)
    }
}
