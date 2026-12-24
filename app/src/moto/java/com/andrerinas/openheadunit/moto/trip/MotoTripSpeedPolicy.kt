package com.andrerinas.openheadunit.moto.trip

import kotlin.math.roundToInt

/** Converts credible instantaneous GPS speeds to the trip computer's km/h representation. */
internal object MotoTripSpeedPolicy {
    const val MAX_DISPLAYABLE_SPEED_KMH = 360
    private const val MAX_PLAUSIBLE_SPEED_MPS = 100f
    private const val MAX_SPEED_ACCURACY_MPS = 5f

    fun displayableSpeedKmh(
        speedMetersPerSecond: Float,
        speedAccuracyMetersPerSecond: Float? = null
    ): Int? {
        if (!speedMetersPerSecond.isFinite() || speedMetersPerSecond < 0f ||
            speedMetersPerSecond > MAX_PLAUSIBLE_SPEED_MPS
        ) return null
        if (speedAccuracyMetersPerSecond != null &&
            (!speedAccuracyMetersPerSecond.isFinite() ||
                speedAccuracyMetersPerSecond < 0f ||
                speedAccuracyMetersPerSecond > MAX_SPEED_ACCURACY_MPS)
        ) return null
        // Near a standstill, GPS speed often jitters around 1-3 km/h. If the measured
        // speed is no greater than its own uncertainty, report zero rather than flicker.
        if (speedAccuracyMetersPerSecond != null &&
            speedMetersPerSecond <= speedAccuracyMetersPerSecond
        ) return 0
        // Round to the nearest whole km/h instead of systematically under-reporting
        // every fractional value by truncating it.
        return (speedMetersPerSecond * 3.6f).roundToInt().coerceAtLeast(0)
    }
}
