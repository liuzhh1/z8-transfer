package com.liuzh.z8transfer.ui

import org.junit.Assert.*
import org.junit.Test

class ArcParameterDialTest {
    @Test fun fractionalDragIsContinuousBeforeAStopChanges() {
        val position = arcDragPosition(2f, ARC_STOP_RADIANS * .2f, 10)
        assertEquals(2.2f, position, .0001f)
    }

    @Test fun clockwiseAndCounterclockwiseDragsAreReversible() {
        val forward = arcDragPosition(3f, ARC_STOP_RADIANS * 1.5f, 10)
        assertEquals(3f, arcDragPosition(forward, -ARC_STOP_RADIANS * 1.5f, 10), .0001f)
    }

    @Test fun rangeIsClampedToAdvertisedStops() {
        assertEquals(0f, arcDragPosition(1f, -10f, 4), 0f)
        assertEquals(3f, arcDragPosition(1f, 10f, 4), 0f)
        assertEquals(0f, arcDragPosition(1f, 10f, 1), 0f)
    }
}
