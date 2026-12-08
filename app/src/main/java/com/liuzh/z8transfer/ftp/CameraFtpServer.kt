package com.liuzh.z8transfer.ftp

import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantLock

internal data class FtpFile(val name: String, val size: Long, val reference: String)

internal interface FtpDestination {
    fun receive(name: String, input: InputStream, expectedSize: Long?, checkActive: () -> Unit, progress: (Long) -> Unit): FtpFile
    fun rename(file: FtpFile, name: String): FtpFile
}

internal sealed interface FtpEvent {
    data class Login(val address: String) : FtpEvent
    data class Progress(val name: String, val bytes: Long) : FtpEvent
    data class Saved(val file: FtpFile) : FtpEvent
    data class Renamed(val oldReference: String, val file: FtpFile) : FtpEvent
    data class Failure(val message: String) : FtpEvent
}

/** A private-LAN FTP receiver. Only the virtual upload directory is visible over FTP. */
internal class CameraFtpServer(
    private val address: Inet4Address,
    port: Int,
    private val password: String,
    private val destination: FtpDestination,
    private val events: (FtpEvent) -> Unit = {},
    private val limits: FtpLimits = FtpLimits(),
) : Closeable {
    private val listener = boundSocket(port, 8)
    val port: Int get() = listener.localPort
    private val closed = AtomicBoolean(false)
    private val admission = FtpAdmission(limits)
    private val resources = ConcurrentHashMap.newKeySet<Closeable>()
    private val transfer = ReentrantLock()
    private val workers = ThreadPoolExecutor(0, 4, 30, TimeUnit.SECONDS, SynchronousQueue()) {
        Thread(it, "z8-ftp-client").apply { isDaemon = true }
    }
    private val received = object : LinkedHashMap<String, FtpFile>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, FtpFile>?): Boolean = size > 5000
    }

    fun serve() {
        try {
            while (!closed.get()) {
                val socket = try { listener.accept() } catch (error: SocketException) {
                    if (closed.get()) break
                    throw error
                }
                val ticket = if (isPrivatePeer(socket.inetAddress)) admission.acquire(socket.inetAddress.hostAddress.orEmpty()) else null
                if (ticket == null) {
                    runCatching { socket.getOutputStream().write("421 Connection limit; retry later\r\n".toByteArray()) }
                    socket.close(); continue
                }
                if (!track(socket)) { ticket.close(); break }
                try {
                    workers.execute {
                        try { Session(socket, ticket).run() } catch (_: IOException) {
                            // Disconnected clients are free to reconnect on a fresh control socket.
                        } finally { ticket.close(); release(socket) }
                    }
                } catch (_: RejectedExecutionException) { ticket.close(); release(socket) }
            }
        } finally {
            close()
            while (!workers.awaitTermination(1, TimeUnit.SECONDS)) {
                // Storage cleanup must finish before a new receiver session can start.
            }
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { listener.close() }
        resources.forEach(::release)
        workers.shutdown()
    }

    private fun boundSocket(port: Int, backlog: Int) = ServerSocket().apply {
        try {
            reuseAddress = true
            bind(InetSocketAddress(address, port), backlog)
        } catch (error: IOException) {
            close()
            throw error
        }
    }

    private fun track(resource: Closeable): Boolean {
        resources += resource
        if (!closed.get()) return true
        release(resource)
        return false
    }

    private fun release(resource: Closeable) {
        resources -= resource
        runCatching { resource.close() }
    }

    private inner class Session(private val control: Socket, private val ticket: FtpAdmission.Ticket) {
        private val input = control.getInputStream().buffered()
        private val output = control.getOutputStream().buffered()
        private var user = ""
        private var loggedIn = false
        private var failures = 0
        private var passive: ServerSocket? = null
        private var expectedSize: Long? = null
        private var renameFrom: String? = null
        private var commandWindow = System.nanoTime()
        private var commandCount = 0
        private fun checkDeadline() {
            if (loggedIn) { control.soTimeout = 15*60*1000; return }
            val remaining = ticket.deadline - System.nanoTime()/1_000_000
            if (remaining <= 0) throw java.net.SocketTimeoutException("FTP authentication deadline")
            control.soTimeout = remaining.coerceAtMost(Int.MAX_VALUE.toLong()).toInt().coerceAtLeast(1)
        }

        private fun checkDeadlineBeforeAdmission() {
            if (System.nanoTime()/1_000_000 >= ticket.deadline) throw java.net.SocketTimeoutException("FTP authentication deadline")
        }
        fun run() {
            control.soTimeout = 15 * 60 * 1000
            if (!isPrivatePeer(control.inetAddress)) return
            reply("220 Z8 Transfer FTP ready")
            try {
                while (!closed.get()) {
                    val line = commandLine(input, ::checkDeadline) ?: break
                    val now = System.nanoTime()
                    if (now-commandWindow >= 1_000_000_000L) { commandWindow=now; commandCount=0 }
                    if (++commandCount > if (loggedIn) 120 else 20) { reply("421 Command rate limit"); return }
                    val verb = line.substringBefore(' ').uppercase(Locale.ROOT)
                    val argument = line.substringAfter(' ', "").trim()
                    when (verb) {
                        "QUIT" -> { reply("221 Goodbye"); return }
                        "USER" -> {
                            if (loggedIn) { reply("503 Already logged in"); continue }
                            user = argument
                            loggedIn = false
                            clearPassive()
                            expectedSize = null
                            renameFrom = null
                            reply("331 Password required")
                        }
                        "PASS" -> {
                            if (loggedIn) { reply("230 Already logged in"); continue }
                            checkDeadline()
                            loggedIn = user == USER && MessageDigest.isEqual(argument.toByteArray(), password.toByteArray())
                            if (loggedIn) {
                                checkDeadlineBeforeAdmission()
                                ticket.authenticate()
                                events(FtpEvent.Login(control.inetAddress.hostAddress.orEmpty()))
                                reply("230 Logged in")
                            } else {
                                failures++
                                reply("530 Invalid credentials")
                                if (failures >= 3) return
                            }
                        }
                        "FEAT" -> reply("211-Features\r\n UTF8\r\n EPSV\r\n SIZE\r\n211 End")
                        "SYST" -> reply("215 UNIX Type: L8")
                        "OPTS" -> reply(if (argument.equals("UTF8 ON", true)) "200 UTF8 enabled" else "501 Unsupported option")
                        else -> if (!loggedIn) reply("530 Log in first") else command(verb, argument)
                    }
                }
            } finally { clearPassive() }
        }

        private fun command(verb: String, argument: String) {
            val previous = renameFrom
            renameFrom = null
            when (verb) {
                "NOOP" -> reply("200 OK")
                "PWD", "XPWD" -> reply("257 \"/\" is the home directory")
                "CWD", "XCWD" -> reply(if (argument in listOf("/", ".", "./")) "250 Directory changed" else "550 Select the home directory")
                "CDUP", "XCUP" -> reply("250 Directory changed")
                "TYPE" -> reply(if (argument.uppercase(Locale.ROOT) in listOf("I", "A", "A N", "L 8")) "200 Type set" else "504 Unsupported type")
                "MODE" -> reply(if (argument.equals("S", true)) "200 Stream mode" else "504 Unsupported mode")
                "STRU" -> reply(if (argument.equals("F", true)) "200 File structure" else "504 Unsupported structure")
                "PASV", "EPSV" -> openPassive(verb, argument)
                "PORT", "EPRT" -> reply("502 Use passive mode")
                "ALLO" -> {
                    val size = argument.substringBefore(' ').toLongOrNull()
                    expectedSize = size?.takeIf { it > 0 }
                    reply(if (size != null && size >= 0) "200 Allocation noted" else "501 Invalid size")
                }
                "SIZE" -> {
                    val file = synchronized(received) { fileName(argument)?.let { received[it] } }
                    reply(if (file != null) "213 ${file.size}" else "550 File not found")
                }
                "STOR" -> {
                    val size = expectedSize
                    expectedSize = null
                    store(argument, size)
                }
                "LIST", "NLST" -> list(verb, argument)
                "RNFR" -> {
                    val name = fileName(argument)
                    renameFrom = synchronized(received) { name?.takeIf { it in received } }
                    reply(if (renameFrom != null) "350 Send RNTO" else "550 File not found")
                }
                "RNTO" -> rename(previous, argument)
                "ABOR" -> { clearPassive(); expectedSize = null; reply("225 No transfer in progress") }
                "RETR", "DELE", "RMD", "MKD", "REST", "APPE" -> reply("550 Uploads to the home directory only")
                else -> reply("502 Command not implemented")
            }
        }

        private fun openPassive(verb: String, argument: String) {
            if (verb == "EPSV" && argument.isNotEmpty() && argument != "1") {
                reply("522 Use IPv4")
                return
            }
            clearPassive()
            val data = try { boundSocket(0, 4) } catch (_: IOException) { reply("425 Cannot open data listener"); return }
            if (!track(data)) return
            data.soTimeout = 12_000
            passive = data
            val port = data.localPort
            if (verb == "EPSV") reply("229 Entering Extended Passive Mode (|||$port|)")
            else reply("227 Entering Passive Mode (${address.address.joinToString(",") { (it.toInt() and 255).toString() }},${port / 256},${port % 256})")
        }

        private fun clearPassive() {
            passive?.let(::release)
            passive = null
        }

        private fun withData(action: (Socket) -> Unit) {
            val waiting = passive
            if (waiting == null) { reply("425 Use PASV or EPSV first"); return }
            passive = null
            var data: Socket? = null
            try {
                reply("150 Opening data connection")
                // A data socket must belong to the same peer as the authenticated control socket.
                val incoming = waiting.accept()
                data = incoming
                if (!track(incoming)) return
                if (incoming.inetAddress != control.inetAddress) { reply("425 Wrong data peer"); return }
                incoming.soTimeout = 35_000
                action(incoming)
            } catch (_: IOException) {
                if (!closed.get()) reply("426 Data connection interrupted")
            } finally {
                data?.let(::release)
                release(waiting)
            }
        }

        private fun store(argument: String, size: Long?) {
            val name = fileName(argument)
            if (name == null) { clearPassive(); reply("553 Invalid file name"); return }
            if (!transfer.tryLock()) { clearPassive(); reply("450 Receiver is busy; retry"); return }
            try {
                withData { data ->
                    var lastUpdate = 0L
                    events(FtpEvent.Progress(name, 0))
                    val file = try {
                        destination.receive(name, data.getInputStream(), size,
                            checkActive = { if (closed.get()) throw IOException("已停止收片") },
                            progress = { bytes ->
                                val now = System.nanoTime()
                                if (now - lastUpdate >= 200_000_000L) {
                                    lastUpdate = now
                                    events(FtpEvent.Progress(name, bytes))
                                }
                            })
                    } catch (error: Exception) {
                        if (!closed.get()) {
                            events(FtpEvent.Failure(error.localizedMessage ?: "文件接收失败"))
                            reply("451 File not saved; keep the original and retry")
                        }
                        return@withData
                    }
                    synchronized(received) { received[name] = file }
                    events(FtpEvent.Saved(file))
                    reply("226 Upload saved")
                }
            } finally { transfer.unlock() }
        }

        private fun list(verb: String, argument: String) {
            if (argument !in listOf("", "/", ".", "./", "-a", "-l", "-la", "-al")) {
                clearPassive()
                reply("550 Use the home directory")
                return
            }
            withData { data ->
                val files = synchronized(received) { received.toList() }
                data.getOutputStream().bufferedWriter(Charsets.UTF_8).use { writer ->
                    for ((name, file) in files) {
                        if (verb == "LIST") writer.write("-rw------- 1 z8 z8 ${file.size} Jan 01 00:00 ")
                        writer.write("$name\r\n")
                    }
                }
                reply("226 Listing complete")
            }
        }

        private fun rename(previous: String?, argument: String) {
            if (previous == null) { reply("503 Send RNFR first"); return }
            val name = fileName(argument)
            if (name == null) { reply("553 Invalid file name"); return }
            if (name == previous) { reply("250 File renamed"); return }
            if (!transfer.tryLock()) { reply("450 Receiver is busy; retry"); return }
            try {
                val file = synchronized(received) { received[previous] }
                if (file == null) { reply("550 File not found"); return }
                val renamed = destination.rename(file, name)
                synchronized(received) { received.remove(previous); received[name] = renamed }
                events(FtpEvent.Renamed(file.reference, renamed))
                reply("250 File renamed")
            } catch (error: Exception) {
                events(FtpEvent.Failure(error.localizedMessage ?: "文件重命名失败"))
                reply("550 Rename failed; original upload kept")
            } finally { transfer.unlock() }
        }

        private fun reply(value: String) {
            output.write("$value\r\n".toByteArray(Charsets.UTF_8))
            output.flush()
        }
    }

    companion object {
        const val USER = "z8"

        fun isPrivatePeer(address: java.net.InetAddress): Boolean {
            if (address !is Inet4Address) return false
            val (first, second) = address.address.map { it.toInt() and 255 }
            return first == 10 || first == 172 && second in 16..31 ||
                first == 192 && second == 168 || first == 169 && second == 254 || address.isLoopbackAddress
        }

        fun fileName(argument: String): String? {
            val name = argument.removePrefix("/")
            if (name.isBlank() || name.startsWith('.') || name.endsWith('.') ||
                name.toByteArray(Charsets.UTF_8).size > 220 ||
                name.any { it.isISOControl() || it == '\uFFFD' || it in "/\\:*?\"<>|" }) return null
            return name
        }

        private fun commandLine(input: InputStream, beforeRead: () -> Unit): String? {
            val bytes = ByteArray(1024)
            var length = 0
            while (length < bytes.size) {
                beforeRead()
                when (val value = input.read()) {
                    -1 -> return null
                    10 -> return String(bytes, 0, if (length > 0 && bytes[length - 1] == 13.toByte()) length - 1 else length, Charsets.UTF_8)
                    else -> bytes[length++] = value.toByte()
                }
            }
            throw IOException("FTP command too long")
        }
    }
}

internal fun copyFtpUpload(input: InputStream, output: OutputStream, expectedSize: Long?,
    checkActive: () -> Unit, progress: (Long) -> Unit): Long {
    val buffer = ByteArray(256 * 1024)
    var total = 0L
    while (true) {
        checkActive()
        val count = input.read(buffer)
        if (count < 0) break
        total += count
        if (expectedSize != null && total > expectedSize) throw IOException("接收字节数超过相机声明的大小")
        output.write(buffer, 0, count)
        progress(total)
    }
    checkActive()
    if (total == 0L || expectedSize != null && total != expectedSize) throw IOException("文件为空或接收不完整，请重传")
    output.flush()
    return total
}
