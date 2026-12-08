package com.liuzh.z8transfer.ftp

import java.io.Closeable

internal data class FtpLimits(val authTimeoutMillis: Long = 15_000, val perIpConnections: Int = 2,
    val unauthenticatedConnections: Int = 3, val attemptsPerWindow: Int = 12, val windowMillis: Long = 30_000)

/** One worker is always reserved from unauthenticated clients; all maps are bounded. */
internal class FtpAdmission(private val limits: FtpLimits, private val clock: () -> Long = { System.nanoTime()/1_000_000 }) {
    private data class Rate(var start: Long, var attempts: Int)
    private val rates = linkedMapOf<String, Rate>()
    private val active = mutableMapOf<String, Int>()
    private var pending = 0
    private var total = 0
    @Synchronized fun acquire(ip: String): Ticket? {
        val now = clock()
        rates.entries.removeAll { now-it.value.start >= limits.windowMillis }
        if (ip !in rates && rates.size >= 256) return null
        val rate = rates.getOrPut(ip) { Rate(now, 0) }
        if (++rate.attempts > limits.attemptsPerWindow || total >= 4 || pending >= limits.unauthenticatedConnections ||
            active.getOrDefault(ip, 0) >= limits.perIpConnections) return null
        active[ip] = active.getOrDefault(ip,0)+1; total++; pending++
        return Ticket(ip, now+limits.authTimeoutMillis)
    }
    inner class Ticket(private val ip: String, val deadline: Long) : Closeable {
        private var authenticated = false
        private var closed = false
        fun authenticate() = synchronized(this@FtpAdmission) {
            if (!authenticated && !closed) { authenticated=true; pending-- }
        }
        override fun close() = synchronized(this@FtpAdmission) {
            if (!closed) {
                closed=true; total--; if (!authenticated) pending--
                val count = active.getValue(ip)-1
                if (count == 0) active.remove(ip) else active[ip]=count
            }
        }
    }
}
