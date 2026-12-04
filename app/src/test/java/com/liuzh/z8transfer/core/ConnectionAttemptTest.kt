package com.liuzh.z8transfer.core

import kotlinx.coroutines.CancellationException
import org.junit.Assert.*
import org.junit.Test

class ConnectionAttemptTest {
    @Test fun cancellationRunsEveryHandlerOnceEvenIfOneCloseFails() {
        val attempt = ConnectionAttempt()
        val closed = mutableListOf<Int>()
        attempt.onAbort { closed += 1 }
        attempt.onAbort { closed += 2; error("close failed") }
        attempt.onAbort { closed += 3 }
        attempt.cancel()
        attempt.cancel()
        assertEquals(listOf(3, 2, 1), closed)
        assertThrows(CancellationException::class.java) { attempt.complete() }
    }

    @Test fun aResourceOpenedAfterCancellationIsClosedImmediately() {
        val attempt = ConnectionAttempt()
        attempt.cancel()
        var closed = false
        assertThrows(CancellationException::class.java) { attempt.onAbort { closed = true } }
        assertTrue(closed)
        assertThrows(CancellationException::class.java) { attempt.ensureActive() }
    }

    @Test fun completedHandshakeKeepsItsEstablishedConnectionOpen() {
        val attempt = ConnectionAttempt()
        var closed = false
        attempt.onAbort { closed = true }
        attempt.complete()
        attempt.cancel()
        assertFalse(closed)
    }
}
