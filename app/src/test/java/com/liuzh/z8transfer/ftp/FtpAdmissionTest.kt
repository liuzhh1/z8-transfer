package com.liuzh.z8transfer.ftp

import org.junit.Assert.*
import org.junit.Test
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Socket
import java.io.InputStream
import kotlin.concurrent.thread

class FtpAdmissionTest {
    @Test fun unauthenticatedPeersCannotOccupyAllWorkersAndPerIpIsBounded() {
        var now=0L
        val gate=FtpAdmission(FtpLimits(),{now})
        val a=gate.acquire("a")!!;val b=gate.acquire("a")!!
        assertNull(gate.acquire("a"))
        val c=gate.acquire("b")!!;assertNull(gate.acquire("c"))
        a.authenticate() // successful authentication releases only the pre-auth reservation.
        val d=gate.acquire("c")!!;assertNull(gate.acquire("d"))
        b.close();b.close();assertNotNull(gate.acquire("d"))
        listOf(a,c,d).forEach { it.close() }
    }
    @Test fun repeatedReconnectsAreRateLimitedAndWindowEventuallyExpires() {
        var now=0L
        val gate=FtpAdmission(FtpLimits(attemptsPerWindow=3,windowMillis=100),{now})
        repeat(3) { gate.acquire("ip")!!.close() }
        assertNull(gate.acquire("ip"));now=101
        assertNotNull(gate.acquire("ip"))
    }
    @Test fun slowDripAndRepeatedUserCannotExtendAbsoluteAuthenticationDeadline() {
        val ip=InetAddress.getByName("127.0.0.1") as Inet4Address
        val storage=object: FtpDestination {
            override fun receive(name:String,input:InputStream,expectedSize:Long?,checkActive:()->Unit,progress:(Long)->Unit):FtpFile=error("not logged in")
            override fun rename(file:FtpFile,name:String)=error("not logged in")
        }
        val server=CameraFtpServer(ip,0,"secret",storage,limits=FtpLimits(authTimeoutMillis=250))
        val worker=thread(isDaemon=true) { server.serve() }
        try {
            Socket(ip,server.port).use { socket ->
                socket.soTimeout=2000
                val input=socket.getInputStream().bufferedReader()
                assertTrue(input.readLine().startsWith("220"))
                val writer=thread(isDaemon=true) { try { repeat(15) {
                    socket.getOutputStream().write("USER z8\r\n".toByteArray());Thread.sleep(40)
                } } catch (_:Exception) {} }
                val started=System.nanoTime()
                while (input.readLine()!=null) { /* responses stop at the absolute deadline */ }
                assertTrue((System.nanoTime()-started)/1_000_000 < 1500)
                writer.join(1000)
            }
            // Slots released after timeout: a legitimate camera can log in.
            Socket(ip,server.port).use { socket ->
                socket.soTimeout=2000;val input=socket.getInputStream().bufferedReader()
                assertTrue(input.readLine().startsWith("220"))
                socket.getOutputStream().write("USER z8\r\nPASS secret\r\n".toByteArray())
                assertTrue(input.readLine().startsWith("331"));assertTrue(input.readLine().startsWith("230"))
            }
        } finally { server.close();worker.join(2500);assertFalse(worker.isAlive) }
    }
}
