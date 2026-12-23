package com.liuzh.z8transfer.scoring

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.liuzh.z8transfer.core.CameraPhoto
import com.liuzh.z8transfer.core.PhotoKind
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PhotoScoreStorageTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val photo = CameraPhoto("session", "camera", 1, "volume", "CF", 1, "DCIM", "A.JPG", 100, 1000, 1000, PhotoKind.JPEG)
    private val value = PhotoScore(6.75f, 1f, .05f, .1f, 200f, ScoreSource.PREVIEW, 1280, 960, 14f, 2f, 1000)

    @Test fun reopenedCacheReusesStableIdentityAcrossReconnectAndPreservesInputQuality() {
        PhotoScoreStore(context, "model-a").use { it.write(mapOf(photo.importKey to value)) }
        val reconnected = photo.copy(sessionId = "new-session", handle = 99)
        assertNotEquals(photo.key, reconnected.key)
        PhotoScoreStore(context, "model-a").use {
            assertEquals(value, it.read(listOf(reconnected.importKey))[reconnected.importKey])
        }
    }

    @Test fun modelOrSourceFileChangesInvalidateTheCache() {
        PhotoScoreStore(context, "model-a").use { it.write(mapOf(photo.importKey to value)) }
        PhotoScoreStore(context, "model-b").use { assertTrue(it.read(listOf(photo.importKey)).isEmpty()) }
        PhotoScoreStore(context, "model-a").use { assertTrue(it.read(listOf(photo.copy(size = 200).importKey)).isEmpty()) }
    }

    @Test fun batchedQueriesHandleMoreThanSqliteVariableLimit() {
        val expected = (0 until 1200).associate { "source-$it" to value.copy(evaluatedAt = it.toLong()) }
        PhotoScoreStore(context, "model-a").use { store ->
            store.write(expected)
            assertEquals(expected, store.read(expected.keys))
        }
    }
}
