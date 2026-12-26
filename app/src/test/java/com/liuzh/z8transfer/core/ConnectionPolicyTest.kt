package com.liuzh.z8transfer.core

import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionPolicyTest {
    @Test fun startupRequiresConsentPermissionReadyIdleAndBothOptIns() {
        val p=ConnectionPolicy()
        fun check(policy:ConnectionPolicy=p, consumed:Boolean=false,consent:Boolean=true,profile:Boolean=true,
            ready:Boolean=true,paused:Boolean=false,busy:Boolean=false,permitted:Boolean=true,ftp:Boolean=false) =
            shouldAutoJoin(policy,consumed,consent,profile,ready,paused,busy,permitted,ftp)
        assertTrue(check());assertFalse(check(p.copy(launchAuto=false)));assertFalse(check(consumed=true))
        assertFalse(check(consent=false));assertFalse(check(profile=false));assertFalse(check(ready=false))
        assertFalse(check(paused=true));assertFalse(check(busy=true));assertFalse(check(permitted=false));assertFalse(check(ftp=true))
    }
    @Test fun firstPlusTwoRetriesAreSequentialAndCleanBeforeNextOpen() = runTest {
        val events=mutableListOf<String>()
        val p=ConnectionPolicy(seconds=15,retries=2)
        val result=connectWithPolicy(p,{true},{a,i -> assertEquals(i,a.number);assertEquals(3,a.total);assertEquals(15_000,a.timeoutMs) },
            StandardTestDispatcher(testScheduler)) { a ->
            events+="open"+a.number
            a.onAbort { events+="close"+a.number }
            if(a.number<3) throw IOException("fixture")
            a.complete(); "ready"
        }
        assertEquals("ready",result);assertEquals(listOf("open1","close1","open2","close2","open3"),events)
    }
    @Test fun timeoutRespectsConfiguredBudgetAndRetryZeroDoesNotRedial() = runTest {
        val p=ConnectionPolicy(seconds=30,retries=0);var calls=0;var closed=0
        try { connectWithPolicy(p,{true},{_,_->},StandardTestDispatcher(testScheduler)) { a ->
            calls++;a.onAbort { closed++ };delay(75_000);true }; fail()
        } catch(e:IOException) { assertTrue(e.message.orEmpty().contains("30")) }
        assertEquals(30_000L,testScheduler.currentTime);assertEquals(1,calls);assertEquals(1,closed)
    }
    @Test fun cancellationDuringBackoffMakesNoFurtherAttempts() = runTest {
        var calls=0
        val j=launch { connectWithPolicy(ConnectionPolicy(),{true},{_,_->},StandardTestDispatcher(testScheduler)) {
            calls++;throw IOException("fixture") } }
        runCurrent();assertEquals(1,calls);j.cancelAndJoin();advanceUntilIdle();assertEquals(1,calls)
    }
    @Test fun explicitDenialIsNeverRetried() = runTest {
        var calls=0
        try { connectWithPolicy(ConnectionPolicy(retries=3),{true},{_,_->},StandardTestDispatcher(testScheduler)) {
            calls++; throw DoNotRetryConnection("denied") };fail()
        } catch(_:DoNotRetryConnection) {}
        assertEquals(1,calls)
    }
    @Test fun stopDuringBackoffAndRevocationAfterHandshakeDiscardResources() = runTest {
        var calls=0;var allowed=true
        try { connectWithPolicy(ConnectionPolicy(),{allowed},{_,_->},StandardTestDispatcher(testScheduler)) {
            calls++;allowed=false;throw IOException("fixture") };fail()
        } catch(_:CancellationException) {}
        assertEquals(1,calls)
        var closed=false;allowed=true
        try { connectWithPolicy(ConnectionPolicy(),{allowed},{_,_->},StandardTestDispatcher(testScheduler)) { a ->
            a.onAbort { closed=true };allowed=false;true };fail()
        } catch(_:CancellationException) {}
        assertTrue(closed)
    }
    @Test fun boundedSettingsRejectInvalidValues() {
        assertThrows(IllegalArgumentException::class.java){ConnectionPolicy(seconds=0)}
        assertThrows(IllegalArgumentException::class.java){ConnectionPolicy(retries=99)}
    }
}
