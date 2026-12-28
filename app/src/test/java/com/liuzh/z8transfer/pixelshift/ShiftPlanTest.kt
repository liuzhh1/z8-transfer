package com.liuzh.z8transfer.pixelshift

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class ShiftPlanTest{
    private fun entry(i:Int)=ShiftMeta(4,i,99,1234,"N",i%2,i/2,listOf(12,8,8256,5504),listOf(100,100,100,100),1,listOf(1))
    @Test fun pickerOrderDoesNotSetFrameOrder(){assertEquals(listOf(1,3,0,2),ShiftMeta.verify(listOf(3,1,4,2).map(::entry)))}
    @Test fun duplicateMissingAndMixedGroupsAreRejected(){
        val good=(1..4).map(::entry)
        for(bad in listOf(good.take(3),good.dropLast(1)+good.first(),good.dropLast(1)+entry(4).copy(firstShutter=999),
            good.dropLast(1)+entry(4).copy(exposure=listOf(9)),good.dropLast(1)+entry(4).copy(serial="X"))){
            assertTrue(runCatching{ShiftMeta.verify(bad)}.isFailure)}
    }
    @Test fun jpegRenamedNefIsRejected(){
        val f=File.createTempFile("bad-z8",".nef");try{f.writeBytes(ByteArray(128){-1}); assertTrue(runCatching{ShiftMeta.read(f)}.isFailure)}finally{f.delete()}
    }
    @Test fun dngIfdGeometryAndByteCountAreConsistent(){
        val m=DoubleArray(20){1.0};val h=dngHeader(16512,11008,6,m);val b=ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(42,b.getShort(2).toInt());val n=b.getShort(8).toInt();val tags=(0 until n).associate{val at=10+it*12;(b.getShort(at).toInt() and 65535) to b.getInt(at+8)}
        assertEquals(16512,tags[256]);assertEquals(11008,tags[257]);assertEquals(h.size,tags[273])
        assertEquals(16512*11008*6,tags[279]);assertEquals(34892,tags[262]);assertEquals(6,tags[274])
    }
}

