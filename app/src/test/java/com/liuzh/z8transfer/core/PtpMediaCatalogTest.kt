package com.liuzh.z8transfer.core

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class PtpMediaCatalogTest {
    private fun le(n: Int) = ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN)
    private fun string(s: String) = if (s.isEmpty()) byteArrayOf(0) else
        byteArrayOf((s.length + 1).toByte()) + (s + Char.MIN_VALUE).toByteArray(Charsets.UTF_16LE)
    private fun catalog(ops: Set<Int> = emptySet(), strict: Boolean = true, cmd: (Int, IntArray) -> PtpReply) =
        PtpMediaCatalog("sessionA", "camera", ops, strict, {}, cmd)

    @Test fun anonymousCardRetainsSessionIdentityAndLabel() {
        val data = le(26).putShort(3).putShort(2).putShort(0).putLong(1000).putLong(200).putInt(1).array()
        val c = catalog { op, args ->
            assertEquals(0x1005, op); assertArrayEquals(intArrayOf(9), args)
            PtpReply(0x2001, data + string("") + string(""))
        }
        assertEquals(PtpMediaCatalog.Card("存储卡", "session:sessionA:1000"), c.card(9))
    }
    @Test fun ordinaryObjectSizeDoesNotReadCameraAgain() =
        assertEquals(500, catalog { _, _ -> error("unexpected I/O") }.objectSize(3,500))
    @Test fun uint64SizeFallsBackFromSinglePropertyToMatchingPropertyList() {
        val ops = mutableListOf<Int>()
        val c = catalog(setOf(0x9803, 0x9805)) { op, args ->
            ops += op
            if (op == 0x9803) PtpReply(0x2005) else {
                assertArrayEquals(intArrayOf(8,0,0xdc04,0,0), args)
                PtpReply(0x2001, le(20).putInt(1).putInt(8).putShort(0xdc04.toShort())
                    .putShort(8).putLong(9_000_000_000L).array())
            }
        }
        assertEquals(9_000_000_000L, c.objectSize(8,0xffffffffL))
        assertEquals(listOf(0x9803,0x9805), ops)
    }
    @Test fun unsupportedLargeSizeRemainsUnknown() =
        assertEquals(UNKNOWN_FILE_SIZE,catalog { _, _ -> error("unexpected I/O") }.objectSize(1,0xffffffffL))

    @Test fun noStorageStillReportsZeroExaminedWithoutReadingAnyObjects() = runTest {
        val c = catalog { op, _ -> assertEquals(0x1004,op); PtpReply(0x2001,le(4).putInt(0).array()) }
        val seen = mutableListOf<Int>()
        c.scan(PhotoScanFilter(), { fail("empty batch") }, seen::add)
        assertEquals(listOf(0),seen)
    }
}
