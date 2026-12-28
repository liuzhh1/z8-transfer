package com.liuzh.z8transfer.core

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class SingleCardScanTest {
    private fun le(n:Int)=ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN)
    private val ok=0x2001
    private fun arr(vararg ids:Int)=le(4+4*ids.size).apply{putInt(ids.size);ids.forEach(::putInt)}.array()
    private fun s(v:String)=if(v=="")byteArrayOf(0) else byteArrayOf((v.length+1).toByte())+(v+"\u0000").toByteArray(Charsets.UTF_16LE)
    private val card=le(26).putShort(3).putShort(2).putShort(0).putLong(1000).putLong(300).putInt(5).array()+s("Foto")+s("vol")
    private fun photo(id:Int)=le(52).putInt(id).putShort(0x3801).putShort(0).putInt(100).array()+s("DSC_0001.NEF")+s("")+s("")
    private suspend fun scenario(ids:IntArray, miss:Int?, op:Int, code:Int, chosen:Int?=null):List<CameraPhoto>{
        val c=PtpMediaCatalog("session","z8",emptySet(),true,{}){o,args->
            val id=args.firstOrNull()
            when {o==0x1004->PtpReply(ok,arr(*ids));id==miss && o==op->PtpReply(code)
                o==0x1005->PtpReply(ok,card);o==0x1007->PtpReply(ok,arr(id!!+100));o==0x1008->PtpReply(ok,photo(id!!-100))
                else->error("unexpected op")}
        }
        val batch=mutableListOf<CameraPhoto>();c.scan(PhotoScanFilter(storageId=chosen),batch::addAll,{})
        return batch
    }
    @Test fun cfexpressOnlyEmptySdFirstOrLast()=runTest{
        for(ids in listOf(intArrayOf(1,2),intArrayOf(2,1)))assertEquals(listOf(1),scenario(ids,2,0x1005,0x2013).map{it.storageId})}
    @Test fun sdOnlySkipsUnavailableCfexpressOnRootListing()=runTest{
        assertEquals(listOf(2),scenario(intArrayOf(1,2),1,0x1007,0x2013).map{it.storageId})}
    @Test fun invalidStorageIdSkippedAndDuplicateIdScannedOnce()=runTest{
        assertEquals(listOf(2),scenario(intArrayOf(1,2,2),1,0x1005,0x2008).map{it.storageId})}
    @Test fun dualCardStillReturnsBoth()=runTest{assertEquals(listOf(1,2),scenario(intArrayOf(1,2),null,0,0).map{it.storageId})}
    @Test fun selectedUnavailableOrStaleStoreIsNotEmptySuccess()=runTest{
        for(id in listOf(1,3))try{scenario(intArrayOf(1,2),1,0x1005,0x2013,id);fail()}catch(e:IOException){assertTrue(e.message!!.contains("不可用"))}}
    @Test fun allAdvertisedUnavailableGivesCardError()=runTest{try{scenario(intArrayOf(1),1,0x1007,0x2013);fail()}catch(e:IOException){assertTrue(e.message!!.contains("不可用"))}}
    @Test fun unrelatedErrorsPropagate()=runTest{try{scenario(intArrayOf(1,2),1,0x1007,0x2019);fail()}catch(e:IOException){assertTrue(e.message!!.contains("2019"))}}
}

