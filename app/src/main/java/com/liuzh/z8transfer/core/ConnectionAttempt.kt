package com.liuzh.z8transfer.core

import kotlinx.coroutines.CancellationException

/** Owns abort handlers until a completed handshake hands its resources to a transport. */
class ConnectionAttempt(val timeoutMs: Long = 45_000L, val number: Int = 1, val total: Int = 1) {
    private val handlers = mutableListOf<() -> Unit>()
    private var cancelled = false
    private var completed = false

    fun onAbort(handler: () -> Unit) {
        synchronized(this) {
            if (!cancelled && !completed) {
                handlers += handler
                return
            }
        }
        runCatching(handler)
        throw CancellationException("相机连接已取消")
    }

    @Synchronized fun ensureActive() {
        if (cancelled) throw CancellationException("相机连接已取消")
    }

    @Synchronized fun complete() {
        ensureActive()
        completed = true
        handlers.clear()
    }

    fun cancel() {
        val pending = synchronized(this) {
            if (cancelled || completed) return
            cancelled = true
            handlers.reversed().also { handlers.clear() }
        }
        pending.forEach { runCatching(it) }
    }
}
