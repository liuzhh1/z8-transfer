package com.liuzh.z8transfer.ftp

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.junit.Assert.*
import org.junit.Test

class CameraFtpServerTest {
    private val ip = InetAddress.getByName("127.0.0.1") as Inet4Address
    private val secret = "1234567890"
    private val content = ByteArray(600_000) { (it * 17).toByte() }

    @Test fun passiveUploadsPreserveOriginalBytesAndUseNewNameOnCollision() = receive { client, storage, _ ->
        client.login()
        assertEquals("250", client.command("CWD /").take(3))
        assertEquals("200", client.command("TYPE I").take(3))
        assertTrue(client.upload("DSC_0001.NEF", content, "PASV").startsWith("226"))
        assertTrue(client.upload("DSC_0001.NEF", content, "EPSV").startsWith("226"))
        assertTrue(client.upload("DSC_0001.JPG", content, "PASV").startsWith("226"))
        assertEquals(setOf("DSC_0001.NEF", "DSC_0001_1.NEF", "DSC_0001.JPG"), storage.files.keys)
        storage.files.values.forEach { assertArrayEquals(content, it) }
        assertEquals("213 ${content.size}", client.command("SIZE DSC_0001.NEF"))
    }

    @Test fun uploadWaitsForStorageCommitBeforeAcknowledging() {
        val writing = CountDownLatch(1)
        val release = CountDownLatch(1)
        val storage = FakeStorage {
            writing.countDown()
            if (!release.await(4, TimeUnit.SECONDS)) throw IOException("Commit timed out")
        }
        receive(storage) { client, _, _ ->
            client.login()
            client.openData("PASV").use { data ->
                client.send("STOR DSC_0001.NEF")
                assertTrue(client.reply().startsWith("150"))
                data.getOutputStream().write(content)
            }
            try {
                assertTrue(writing.await(4, TimeUnit.SECONDS))
                assertEquals(0, client.pendingBytes())
            } finally { release.countDown() }
            assertTrue(client.reply().startsWith("226"))
        }
    }

    @Test fun storageFailureDoesNotAcknowledgeOrClaimSuccess() = receive(FakeStorage { throw IOException("USB disk removed") }) { client, storage, events ->
        client.login()
        assertTrue(client.upload("DSC_0001.NEF", content).startsWith("451"))
        assertTrue(storage.files.isEmpty())
        assertTrue(events.any { it is FtpEvent.Failure && it.message == "USB disk removed" })
        assertFalse(events.any { it is FtpEvent.Saved })
        assertTrue(client.command("SIZE DSC_0001.NEF").startsWith("550"))
    }

    @Test fun refusesTruncatedUploadWithDeclaredSizeAndAcceptsRetry() = receive { client, storage, _ ->
        client.login()
        assertTrue(client.command("ALLO ${content.size}").startsWith("200"))
        assertTrue(client.upload("DSC_0001.NEF", content.copyOf(3000)).startsWith("451"))
        assertTrue(storage.files.isEmpty())
        assertTrue(client.upload("DSC_0001.NEF", content).startsWith("226"))
        assertArrayEquals(content, storage.files["DSC_0001.NEF"])
    }

    @Test fun refusesAnonymousAccessAndUnsafePathsAndSupportsSafeRename() = receive { client, storage, _ ->
        assertTrue(client.command("PASV").startsWith("530"))
        assertTrue(client.command("USER anonymous").startsWith("331"))
        assertTrue(client.command("PASS $secret").startsWith("530"))
        client.login()
        assertTrue(client.command("STOR ../escape.NEF").startsWith("553"))
        assertTrue(client.command("STOR subdir/escape.NEF").startsWith("553"))
        assertTrue(client.command("PORT 127,0,0,1,10,1").startsWith("502"))
        assertTrue(client.upload("临时文件.part", content).startsWith("226"))
        assertTrue(client.command("RNFR 临时文件.part").startsWith("350"))
        assertTrue(client.command("RNTO DSC_0001.NEF").startsWith("250"))
        assertTrue(client.command("DELE DSC_0001.NEF").startsWith("550"))
        assertArrayEquals(content, storage.files["DSC_0001.NEF"])
    }

    @Test fun stoppingClosesAnOpenUploadAndRollsItBack() {
        val events = CopyOnWriteArrayList<FtpEvent>()
        val storage = FakeStorage()
        val server = CameraFtpServer(ip, 0, secret, storage, { events.add(it) })
        val worker = thread(isDaemon = true) { server.serve() }
        try {
            Client(server.port).use { client ->
                client.login()
                client.openData("PASV").use { data ->
                    client.send("STOR DSC_0001.NEF")
                    assertTrue(client.reply().startsWith("150"))
                    data.getOutputStream().write(content.copyOf(4096))
                    server.close()
                    worker.join(4500)
                    assertFalse("Receiver must stop without waiting for the data timeout", worker.isAlive)
                    assertTrue(storage.files.isEmpty())
                    assertFalse(events.any { it is FtpEvent.Saved })
                }
            }
        } finally { server.close(); worker.join(4500) }
    }

    private fun receive(storage: FakeStorage = FakeStorage(), test: (Client, FakeStorage, List<FtpEvent>) -> Unit) {
        val events = CopyOnWriteArrayList<FtpEvent>()
        val server = CameraFtpServer(ip, 0, secret, storage, { events.add(it) })
        val worker = thread(isDaemon = true) { server.serve() }
        try { Client(server.port).use { test(it, storage, events) } }
        finally { server.close(); worker.join(4500); assertFalse(worker.isAlive) }
    }

    private class FakeStorage(private val commit: () -> Unit = {}) : FtpDestination {
        val files = linkedMapOf<String, ByteArray>()
        override fun receive(name: String, input: InputStream, expectedSize: Long?, checkActive: () -> Unit, progress: (Long) -> Unit): FtpFile {
            val buffer = ByteArrayOutputStream()
            val size = copyFtpUpload(input, buffer, expectedSize, checkActive, progress)
            commit()
            checkActive()
            val unique = if (name in files) name.substringBeforeLast('.') + "_1." + name.substringAfterLast('.') else name
            files[unique] = buffer.toByteArray()
            return FtpFile(unique, size, unique)
        }
        override fun rename(file: FtpFile, name: String): FtpFile {
            files[name] = checkNotNull(files.remove(file.reference))
            return file.copy(name = name, reference = name)
        }
    }

    private inner class Client(port: Int) : AutoCloseable {
        private val socket = Socket(ip, port).apply { soTimeout = 4500 }
        private val input = socket.getInputStream().bufferedReader(Charsets.UTF_8)
        private val output = socket.getOutputStream().bufferedWriter(Charsets.UTF_8)
        init { assertTrue(reply().startsWith("220")) }
        fun pendingBytes() = socket.getInputStream().available()
        fun reply() = input.readLine().orEmpty()
        fun send(line: String) { output.write("$line\r\n"); output.flush() }
        fun command(line: String): String { send(line); return reply() }
        fun login() {
            assertTrue(command("USER z8").startsWith("331"))
            assertTrue(command("PASS $secret").startsWith("230"))
        }
        fun openData(mode: String): Socket {
            val reply = command(mode)
            val port = if (mode == "EPSV") {
                assertTrue(reply.startsWith("229"))
                reply.substringAfter("|||").substringBefore('|').toInt()
            } else {
                assertTrue(reply.startsWith("227"))
                val octets = reply.substringAfter('(').substringBefore(')').split(',').map(String::toInt)
                assertEquals(listOf(127, 0, 0, 1), octets.take(4))
                octets[4] * 256 + octets[5]
            }
            return Socket(ip, port).apply { soTimeout = 4500 }
        }
        fun upload(name: String, bytes: ByteArray, mode: String = "EPSV"): String {
            openData(mode).use { data ->
                send("STOR $name")
                assertTrue(reply().startsWith("150"))
                data.getOutputStream().write(bytes)
            }
            return reply()
        }
        override fun close() { socket.close() }
    }
}
