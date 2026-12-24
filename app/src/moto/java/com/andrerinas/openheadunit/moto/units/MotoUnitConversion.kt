package com.andrerinas.openheadunit.moto.units

import com.andrerinas.openheadunit.utils.Settings

/** Pure unit conversions; trip state always remains stored in SI units. */
internal object MotoUnitConversion {
    fun speedFromKmh(speedKmh: Int, unit: Settings.MotoSpeedUnit): Double =
        speedFromKmh(speedKmh.toDouble(), unit)

    /** Preserve fractional source values for weather and other measured speeds. */
    fun speedFromKmh(speedKmh: Double, unit: Settings.MotoSpeedUnit): Double {
        val safeSpeedKmh = if (speedKmh.isFinite()) speedKmh.coerceAtLeast(0.0) else 0.0
        return when (unit) {
            Settings.MotoSpeedUnit.KMH -> safeSpeedKmh
            Settings.MotoSpeedUnit.MPH -> safeSpeedKmh * KMH_TO_MPH
            Settings.MotoSpeedUnit.KNOTS -> safeSpeedKmh / KMH_PER_KNOT
        }
    }

    fun speedLabel(unit: Settings.MotoSpeedUnit): String =
        when (unit) {
            Settings.MotoSpeedUnit.KMH -> "km/h"
            Settings.MotoSpeedUnit.MPH -> "mph"
            Settings.MotoSpeedUnit.KNOTS -> "kn"
        }

    fun distanceFromMeters(distanceMeters: Double, unit: Settings.MotoDistanceUnit): Double {
        val safeDistanceMeters = if (distanceMeters.isFinite()) {
            distanceMeters.coerceAtLeast(0.0)
        } else {
            0.0
        }
        return when (unit) {
            Settings.MotoDistanceUnit.KILOMETERS -> safeDistanceMeters / METERS_PER_KILOMETER
            Settings.MotoDistanceUnit.MILES -> safeDistanceMeters / METERS_PER_MILE
            Settings.MotoDistanceUnit.NAUTICAL_MILES -> safeDistanceMeters / METERS_PER_NAUTICAL_MILE
        }
    }

    fun distanceLabel(unit: Settings.MotoDistanceUnit): String =
        when (unit) {
            Settings.MotoDistanceUnit.KILOMETERS -> "km"
            Settings.MotoDistanceUnit.MILES -> "mi"
            Settings.MotoDistanceUnit.NAUTICAL_MILES -> "NM"
        }

    private const val KMH_TO_MPH = 0.621371
    private const val KMH_PER_KNOT = 1.852
    private const val METERS_PER_KILOMETER = 1_000.0
    private const val METERS_PER_MILE = 1_609.344
    private const val METERS_PER_NAUTICAL_MILE = 1_852.0
}
