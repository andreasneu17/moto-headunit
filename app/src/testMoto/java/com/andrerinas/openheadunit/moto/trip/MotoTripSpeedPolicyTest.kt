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
    fun roundsFractionalKilometresPerHourToNearestInteger() {
        assertEquals(72, MotoTripSpeedPolicy.displayableSpeedKmh(19.99f))
        assertEquals(72, MotoTripSpeedPolicy.displayableSpeedKmh(20.13f))
        assertEquals(73, MotoTripSpeedPolicy.displayableSpeedKmh(20.14f))
    }

    @Test
    fun acceptsMissingOrSufficientSpeedAccuracy() {
        assertEquals(72, MotoTripSpeedPolicy.displayableSpeedKmh(20f, null))
        assertEquals(72, MotoTripSpeedPolicy.displayableSpeedKmh(20f, 5f))
    }

    @Test
    fun suppressesNearStationaryGpsJitterWithinSpeedUncertainty() {
        assertEquals(0, MotoTripSpeedPolicy.displayableSpeedKmh(0.5f, 1.0f))
        assertEquals(0, MotoTripSpeedPolicy.displayableSpeedKmh(1.0f, 1.0f))
        assertEquals(7, MotoTripSpeedPolicy.displayableSpeedKmh(2.0f, 1.0f))
    }

    @Test
    fun rejectsInvalidOrPoorSpeedAccuracy() {
        assertNull(MotoTripSpeedPolicy.displayableSpeedKmh(20f, Float.NaN))
        assertNull(MotoTripSpeedPolicy.displayableSpeedKmh(20f, Float.POSITIVE_INFINITY))
        assertNull(MotoTripSpeedPolicy.displayableSpeedKmh(20f, -0.1f))
        assertNull(MotoTripSpeedPolicy.displayableSpeedKmh(20f, 5.01f))
    }

    @Test
    fun rejectsInvalidAndImplausibleSpeed() {
        assertNull(MotoTripSpeedPolicy.displayableSpeedKmh(Float.NaN))
        assertNull(MotoTripSpeedPolicy.displayableSpeedKmh(Float.POSITIVE_INFINITY))
        assertNull(MotoTripSpeedPolicy.displayableSpeedKmh(-0.1f))
        assertNull(MotoTripSpeedPolicy.displayableSpeedKmh(100.1f))
    }
}
