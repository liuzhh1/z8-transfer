package com.liuzh.z8transfer.core

import android.content.Context
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.*

internal data class ConnectionPolicy(val launchAuto: Boolean = true, val seconds: Int = 45, val retries: Int = 2) {
    init { require(seconds in secondsOptions && retries in retriesOptions) }
    val attempts get() = retries + 1
    companion object {
        val secondsOptions = listOf(15, 30, 45, 60, 90)
        val retriesOptions = 0..3
    }
}

/** One persisted source of truth shared by the connection coordinator and settings. */
internal class ConnectionPolicyStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("studio_preferences_v1", Context.MODE_PRIVATE)
    fun read() = ConnectionPolicy(
        runCatching { prefs.getBoolean("launch_auto",true) }.getOrDefault(true),
        runCatching { prefs.getInt("connect_seconds",45) }.getOrDefault(45).takeIf { it in ConnectionPolicy.secondsOptions } ?: 45,
        runCatching { prefs.getInt("connect_retries",2) }.getOrDefault(2).coerceIn(ConnectionPolicy.retriesOptions))
    fun write(v: ConnectionPolicy) { prefs.edit().putBoolean("launch_auto",v.launchAuto).putInt("connect_seconds",v.seconds).putInt("connect_retries",v.retries).apply() }
}

/** Startup never asks for an Android permission and never overrides an explicit stop. */
internal fun shouldAutoJoin(policy: ConnectionPolicy, consumed: Boolean, consent: Boolean, profileEligible: Boolean,
    profileReady: Boolean, paused: Boolean, busy: Boolean, permitted: Boolean, ftpActive: Boolean) =
    policy.launchAuto && !consumed && consent && profileEligible && profileReady && !paused && !busy && permitted && !ftpActive

/** One bounded recovery cycle per minute; explicit pause and independent modes always win. */
internal fun shouldRecoverWifi(policy: ConnectionPolicy, sameEnabledProfile: Boolean, foreground: Boolean,
    paused: Boolean, busy: Boolean, ftp: Boolean, elapsedSinceRecoveryMs: Long): Boolean =
    policy.launchAuto && sameEnabledProfile && foreground && !paused && !busy && !ftp && elapsedSinceRecoveryMs >= 60_000

internal class DoNotRetryConnection(message: String) : IOException(message)

/** Only handshake work runs here. Each failure releases resources before a serial retry.
 * The watchdog closes sockets / USB handles even when the driver's read is blocking.
 * Never retry cancellation, a denied/missing permission, or Android's declined network request. */
internal suspend fun <T: Any> connectWithPolicy(
    policy: ConnectionPolicy, allowed: () -> Boolean, report: (ConnectionAttempt, Int) -> Unit,
    abortDispatcher: CoroutineDispatcher = Dispatchers.IO, open: suspend (ConnectionAttempt) -> T
): T {
    val budget = policy.seconds * 1000L
    for (index in 1..policy.attempts) {
        currentCoroutineContext().ensureActive()
        if (!allowed()) throw CancellationException("连接条件已改变")
        val attempt = ConnectionAttempt(budget,index,policy.attempts)
        report(attempt,index)
        var success = false
        try {
            val value = coroutineScope {
                val expired = AtomicBoolean(false)
                val guard = launch {
                    delay(budget); expired.set(true); withContext(abortDispatcher) { attempt.cancel() }
                }
                try {
                    val opened = try { withTimeoutOrNull(budget) { open(attempt) } }
                    catch (e: CancellationException) {
                        currentCoroutineContext().ensureActive()
                        if (expired.get()) null else throw e
                    }
                    if (opened == null || expired.get()) throw IOException("本次连接超过 " + policy.seconds + " 秒")
                    opened
                } finally { guard.cancelAndJoin() }
            }
            currentCoroutineContext().ensureActive()
            if (!allowed()) throw CancellationException("连接条件已改变")
            attempt.ensureActive()
            success = true
            return value
        } catch (e: IOException) {
            if (e is DoNotRetryConnection || index == policy.attempts) throw e
        } finally {
            if (!success) withContext(NonCancellable + abortDispatcher) { attempt.cancel() }
        }
        delay(when(index) { 1 -> 800L; 2 -> 1800L; else -> 3500L })
    }
    error("连接尝试已结束")
}
