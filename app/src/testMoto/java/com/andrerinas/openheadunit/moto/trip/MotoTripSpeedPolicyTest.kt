package com.andrerinas.openheadunit.moto.trip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MotoTripSpeedPolicyTest {

    @Test
    fun convertsSpeedAndAcceptsStationaryAndUpperBoundary() {
        assertEquals(72, MotoTripSpeedPolicy.displayableSpeedKmh(20f))
        assertEquals(0, MotoTripSpeedPolicy.displayableSpeedKmh(0f))
        assertEquals(360, MotoTripSpeedPolicy.displayableSpeedKmh(100f))
    }

    @Test
    fun rejectsInvalidAndImplausibleSpeed() {
        assertNull(MotoTripSpeedPolicy.displayableSpeedKmh(Float.NaN))
        assertNull(MotoTripSpeedPolicy.displayableSpeedKmh(Float.POSITIVE_INFINITY))
        assertNull(MotoTripSpeedPolicy.displayableSpeedKmh(-0.1f))
        assertNull(MotoTripSpeedPolicy.displayableSpeedKmh(100.1f))
    }
}
