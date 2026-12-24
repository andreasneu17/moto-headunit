package com.andrerinas.openheadunit.moto.dashboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MotoDashboardSpeedPolicyTest {

    @Test
    fun convertsAccurateGpsSpeedToKilometresPerHour() {
        assertEquals(72, MotoDashboardSpeedPolicy.displayableSpeedKmh(20f, 8f))
    }

    @Test
    fun rejectsMissingOrPoorAccuracy() {
        assertNull(MotoDashboardSpeedPolicy.displayableSpeedKmh(12f, null))
        assertNull(MotoDashboardSpeedPolicy.displayableSpeedKmh(12f, 36f))
    }

    @Test
    fun rejectsPoorOptionalSpeedAccuracyButAcceptsMissingAccuracy() {
        assertEquals(72, MotoDashboardSpeedPolicy.displayableSpeedKmh(20f, 8f, null))
        assertEquals(72, MotoDashboardSpeedPolicy.displayableSpeedKmh(20f, 8f, 5f))
        assertNull(MotoDashboardSpeedPolicy.displayableSpeedKmh(20f, 8f, 5.1f))
    }

    @Test
    fun acceptsExactPositionAccuracyLimitAndRejectsValuesBeyondIt() {
        assertEquals(36, MotoDashboardSpeedPolicy.displayableSpeedKmh(10f, 35f))
        assertNull(MotoDashboardSpeedPolicy.displayableSpeedKmh(10f, 35.01f))
        assertNull(MotoDashboardSpeedPolicy.displayableSpeedKmh(10f, -0.1f))
        assertNull(MotoDashboardSpeedPolicy.displayableSpeedKmh(10f, Float.NaN))
        assertNull(MotoDashboardSpeedPolicy.displayableSpeedKmh(10f, Float.POSITIVE_INFINITY))
    }

    @Test
    fun rejectsInvalidOrImplausibleSpeed() {
        assertNull(MotoDashboardSpeedPolicy.displayableSpeedKmh(Float.NaN, 5f))
        assertNull(MotoDashboardSpeedPolicy.displayableSpeedKmh(Float.POSITIVE_INFINITY, 5f))
        assertNull(MotoDashboardSpeedPolicy.displayableSpeedKmh(-1f, 5f))
        assertNull(MotoDashboardSpeedPolicy.displayableSpeedKmh(101f, 5f))
    }

    @Test
    fun acceptsStationaryAccurateFix() {
        assertEquals(0, MotoDashboardSpeedPolicy.displayableSpeedKmh(0f, 3f))
    }
}
