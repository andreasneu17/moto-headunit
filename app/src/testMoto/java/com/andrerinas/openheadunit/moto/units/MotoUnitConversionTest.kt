package com.andrerinas.openheadunit.moto.units

import com.andrerinas.openheadunit.utils.Settings
import org.junit.Assert.assertEquals
import org.junit.Test

class MotoUnitConversionTest {
    @Test
    fun convertsKilometresPerHourToMilesPerHour() {
        assertEquals(62.1371, MotoUnitConversion.speedFromKmh(100, Settings.MotoSpeedUnit.MPH), 0.001)
    }

    @Test
    fun convertsKilometresPerHourToKnots() {
        assertEquals(53.9957, MotoUnitConversion.speedFromKmh(100, Settings.MotoSpeedUnit.KNOTS), 0.001)
    }

    @Test
    fun convertsMetresToNauticalMiles() {
        assertEquals(1.0, MotoUnitConversion.distanceFromMeters(1_852.0, Settings.MotoDistanceUnit.NAUTICAL_MILES), 0.0001)
    }

    @Test
    fun convertsMetresToMiles() {
        assertEquals(1.0, MotoUnitConversion.distanceFromMeters(1_609.344, Settings.MotoDistanceUnit.MILES), 0.0001)
    }

    @Test
    fun keepsMetricUnitsUnchanged() {
        assertEquals(100.0, MotoUnitConversion.speedFromKmh(100, Settings.MotoSpeedUnit.KMH), 0.0)
        assertEquals(1.0, MotoUnitConversion.distanceFromMeters(1_000.0, Settings.MotoDistanceUnit.KILOMETERS), 0.0)
    }

    @Test
    fun clampsNegativeSpeedAndDistanceToZero() {
        Settings.MotoSpeedUnit.values().forEach { unit ->
            assertEquals(0.0, MotoUnitConversion.speedFromKmh(-1, unit), 0.0)
        }
        Settings.MotoDistanceUnit.values().forEach { unit ->
            assertEquals(0.0, MotoUnitConversion.distanceFromMeters(-100.0, unit), 0.0)
        }
    }

    @Test
    fun replacesNonFiniteDistanceWithZero() {
        Settings.MotoDistanceUnit.values().forEach { unit ->
            assertEquals(0.0, MotoUnitConversion.distanceFromMeters(Double.NaN, unit), 0.0)
            assertEquals(0.0, MotoUnitConversion.distanceFromMeters(Double.POSITIVE_INFINITY, unit), 0.0)
            assertEquals(0.0, MotoUnitConversion.distanceFromMeters(Double.NEGATIVE_INFINITY, unit), 0.0)
        }
    }
}
