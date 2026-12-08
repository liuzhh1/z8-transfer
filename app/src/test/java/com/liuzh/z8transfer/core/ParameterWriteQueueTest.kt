package com.liuzh.z8transfer.core

import org.junit.Assert.*
import org.junit.Test

class ParameterWriteQueueTest {
    private fun iso(value: Long) = RemoteAction.SetParameter(ShootingSetting.ISO, value)

    @Test fun rapidValuesSendOnlyFirstAndLatestAfterReadback() {
        val queue = ParameterWriteQueue()
        val sent = mutableListOf<RemoteAction.SetParameter>()
        assertTrue(queue.offer(iso(100)))
        sent += queue.poll()!!
        assertTrue(queue.pending)
        queue.offer(iso(200))
        queue.offer(iso(400))
        assertNull(queue.poll()) // The first write is still awaiting readback.
        queue.complete(success = true)
        assertTrue(queue.pending)
        sent += queue.poll()!!
        assertEquals(listOf(iso(100), iso(400)), sent)
        queue.complete(success = true)
        assertFalse(queue.pending)
        assertNull(queue.poll())
    }

    @Test fun independentSettingsEachRetainTheirLatestValue() {
        val queue = ParameterWriteQueue()
        queue.offer(iso(100))
        assertEquals(iso(100), queue.poll())
        queue.offer(RemoteAction.SetParameter(ShootingSetting.SHUTTER, 1000))
        queue.offer(iso(200))
        queue.offer(RemoteAction.SetParameter(ShootingSetting.SHUTTER, 2000))
        queue.offer(iso(400))
        queue.complete(success = true)
        assertEquals(RemoteAction.SetParameter(ShootingSetting.SHUTTER, 2000), queue.poll())
        queue.complete(success = true)
        assertEquals(iso(400), queue.poll())
        queue.complete(success = true)
        assertFalse(queue.pending)
    }

    @Test fun failureDiscardsPendingValuesWithoutAutomaticRetry() {
        val queue = ParameterWriteQueue()
        queue.offer(iso(100))
        assertEquals(iso(100), queue.poll())
        queue.offer(iso(200))
        queue.offer(iso(400))
        queue.complete(success = false)
        assertFalse(queue.pending)
        assertNull(queue.poll())
        queue.complete(success = true)
        assertNull(queue.poll())
        queue.offer(iso(800)) // Only a fresh explicit value starts another burst.
        assertEquals(iso(800), queue.poll())
    }

    @Test fun clearDiscardsInflightAndWaitingValuesForNextLifecycle() {
        val queue = ParameterWriteQueue()
        queue.offer(iso(100))
        queue.poll()
        queue.offer(iso(400))
        queue.clear()
        assertFalse(queue.pending)
        assertNull(queue.poll())
        queue.clear()
        queue.offer(iso(800))
        assertEquals(iso(800), queue.poll())
        queue.complete(success = true)
        assertFalse(queue.pending)
    }

    @Test fun shutterFocusAndOtherActionsAreNeverRetainedOrReplayed() {
        val queue = ParameterWriteQueue()
        val otherActions = listOf(RemoteAction.Capture(true), RemoteAction.Capture(false), RemoteAction.Focus,
            RemoteAction.FocusAt(FocusPoint(0.5f, 0.5f), LiveViewGeometry(640, 480, 640, 480, 640, 480, 320, 240)),
            RemoteAction.Start, RemoteAction.Pause, RemoteAction.ReadParameters,
            RemoteAction.ReadParameterGroup(ShootingGroup.COMMON),
            RemoteAction.SetTextParameter(ShootingSetting.ISO, "100"))
        queue.offer(iso(100))
        assertEquals(iso(100), queue.poll())
        otherActions.forEach { assertFalse(queue.offer(it)) }
        queue.complete(success = true)
        assertNull(queue.poll())
        assertFalse(queue.pending)
        otherActions.forEach { assertFalse(queue.offer(it)) }
        assertNull(queue.poll())
    }
}
