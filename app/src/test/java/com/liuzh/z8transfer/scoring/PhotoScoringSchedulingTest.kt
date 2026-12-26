package com.liuzh.z8transfer.scoring

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.liuzh.z8transfer.core.CameraPhoto
import com.liuzh.z8transfer.core.PhotoKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PhotoScoringSchedulingTest {
    private val photo = CameraPhoto("session", "camera", 1, "volume", "CF", 1, "DCIM", "A.JPG", 100, 1000, 1000, PhotoKind.JPEG)

    @Test fun busyAndScrollingGatesPreventImageAcquisitionAndCachedRunsAvoidInference() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        val gate = MutableStateFlow<String?>("相机任务优先")
        var acquired = 0; var inferred = 0
        val bitmap = Bitmap.createBitmap(224, 224, Bitmap.Config.ARGB_8888)
        val scorer = PhotoScoringController(context, scope, gate,
            { _, readMissing -> assertFalse(readMissing); acquired++; ScoreImage(bitmap, ScoreSource.THUMBNAIL) },
            engineFactory = { object : PhotoScoringEngine {
                override fun evaluate(image: ScoreImage): PhotoScore {
                    inferred++
                    return PhotoScore(7f, 1f, 0f, 0f, 100f, image.source, 224, 224, 12f, 1f, 1000)
                }
                override fun close() = Unit
            } }, workerDispatcher = dispatcher, publicationDispatcher = dispatcher, identityOverride = "test-model")
        try {
            assertTrue(scorer.start(listOf(photo), listOf(photo), false))
            runCurrent()
            assertEquals(0, acquired); assertEquals(0, inferred)
            scorer.setInteractionBusy(true)
            gate.value = null
            runCurrent()
            assertEquals(0, acquired)
            scorer.setInteractionBusy(false)
            advanceUntilIdle()
            assertEquals(1, inferred); assertEquals(1, acquired)
            assertEquals(7f, scorer.score(photo)?.aesthetic)
            assertFalse(scorer.progress.value.running)
            assertTrue(scorer.start(listOf(photo), listOf(photo), false))
            advanceUntilIdle()
            assertEquals(1, inferred); assertEquals(1, acquired)
            assertEquals(1, scorer.progress.value.cached)
        } finally { scorer.close(); advanceUntilIdle(); scope.cancel(); bitmap.recycle() }
    }

    @Test fun cancellingAWaitingBatchDoesNotResumeAfterTheCameraBecomesIdle() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        val gate = MutableStateFlow<String?>("收片中")
        var acquired = 0
        val scorer = PhotoScoringController(context, scope, gate, { _, _ -> acquired++; null },
            workerDispatcher = dispatcher, publicationDispatcher = dispatcher, identityOverride = "test-cancel")
        try {
            scorer.start(listOf(photo), listOf(photo), true)
            runCurrent()
            scorer.cancel()
            advanceUntilIdle()
            gate.value = null
            advanceUntilIdle()
            assertEquals(0, acquired)
            assertFalse(scorer.progress.value.running)
            assertTrue(scorer.progress.value.message.contains("已停止"))
        } finally { scorer.close(); advanceUntilIdle(); scope.cancel() }
    }
}
