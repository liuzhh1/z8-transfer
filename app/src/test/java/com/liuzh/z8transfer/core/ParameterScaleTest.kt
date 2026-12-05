package com.liuzh.z8transfer.core

import org.junit.Assert.*
import org.junit.Test

class ParameterScaleTest {
    @Test fun nikonShutterStopsAreOrderedByDurationAndNeverInvented() {
        val stops = listOf(0x100faL, 0x101f4L, 0x1003cL, 0xffffffffL)
        val p = ShootingParameter(ShootingSetting.SHUTTER, DeviceProperty(0xd100,6,true,0x100fa,stops))
        val scale = ParameterScale(p)
        assertEquals(3,scale.count)
        assertEquals(listOf(0x1003cL,0x100faL,0x101f4L),(0 until scale.count).map(scale::valueAt))
        for (i in 0 until scale.count) { assertEquals(i,scale.indexOf(scale.valueAt(i))); assertTrue(p.accepts(scale.valueAt(i))) }
    }
    @Test fun signedCompensationAndIsoAutoRemainSelectable() {
        val ev = ParameterScale(ShootingParameter(ShootingSetting.EXPOSURE,DeviceProperty(0x5010,3,true,0,listOf(333,0,-333))))
        assertEquals(-333L,ev.valueAt(0)); assertEquals(1,ev.indexOf(0))
        val iso = ParameterScale(ShootingParameter(ShootingSetting.ISO,DeviceProperty(0x500f,4,true,100,listOf(65535,400,100))))
        assertEquals(65535L,iso.valueAt(2))
    }
    @Test fun lazyKelvinRangePreservesExactCameraStepAndEndpoints() {
        val p = ShootingParameter(ShootingSetting.COLOR_TEMPERATURE,
            DeviceProperty(0xd01e,4,true,6500,emptyList(),PropertyRange(2500,10000,1)))
        val scale = ParameterScale(p)
        assertEquals(7501,scale.count); assertEquals(2500L,scale.valueAt(0)); assertEquals(10000L,scale.valueAt(scale.count-1))
        assertEquals(7601L,scale.valueAt(scale.indexOf(7601)))
        assertTrue(p.accepts(scale.valueAt(scale.indexOf(7601))))
    }
}
