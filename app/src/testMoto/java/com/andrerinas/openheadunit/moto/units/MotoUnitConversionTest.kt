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
    fun preservesFractionalSpeedValuesAcrossUnitConversions() {
        assertEquals(12.5, MotoUnitConversion.speedFromKmh(12.5, Settings.MotoSpeedUnit.KMH), 0.0)
        assertEquals(7.7671375, MotoUnitConversion.speedFromKmh(12.5, Settings.MotoSpeedUnit.MPH), 0.0000001)
        assertEquals(12.5 / 1.852, MotoUnitConversion.speedFromKmh(12.5, Settings.MotoSpeedUnit.KNOTS), 0.0000001)
    }

    @Test
    fun replacesNegativeAndNonFiniteSpeedValuesWithZero() {
        Settings.MotoSpeedUnit.values().forEach { unit ->
            assertEquals(0.0, MotoUnitConversion.speedFromKmh(-0.1, unit), 0.0)
            assertEquals(0.0, MotoUnitConversion.speedFromKmh(Double.NaN, unit), 0.0)
            assertEquals(0.0, MotoUnitConversion.speedFromKmh(Double.POSITIVE_INFINITY, unit), 0.0)
            assertEquals(0.0, MotoUnitConversion.speedFromKmh(Double.NEGATIVE_INFINITY, unit), 0.0)
        }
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
    fun exposesMatchingLabelsForEverySupportedUnit() {
        assertEquals("km/h", MotoUnitConversion.speedLabel(Settings.MotoSpeedUnit.KMH))
        assertEquals("mph", MotoUnitConversion.speedLabel(Settings.MotoSpeedUnit.MPH))
        assertEquals("kn", MotoUnitConversion.speedLabel(Settings.MotoSpeedUnit.KNOTS))

        assertEquals("km", MotoUnitConversion.distanceLabel(Settings.MotoDistanceUnit.KILOMETERS))
        assertEquals("mi", MotoUnitConversion.distanceLabel(Settings.MotoDistanceUnit.MILES))
        assertEquals("NM", MotoUnitConversion.distanceLabel(Settings.MotoDistanceUnit.NAUTICAL_MILES))
    }

    @Test
    fun convertsOneNauticalMileAndOneStatuteMileExactly() {
        assertEquals(
            1.0,
            MotoUnitConversion.distanceFromMeters(1_852.0, Settings.MotoDistanceUnit.NAUTICAL_MILES),
            0.0
        )
        assertEquals(
            1.0,
            MotoUnitConversion.distanceFromMeters(1_609.344, Settings.MotoDistanceUnit.MILES),
            0.0
        )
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
