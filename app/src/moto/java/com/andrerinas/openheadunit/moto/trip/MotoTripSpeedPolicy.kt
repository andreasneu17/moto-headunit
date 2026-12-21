package com.andrerinas.openheadunit.moto.trip

/** Converts credible instantaneous GPS speeds to the trip computer's km/h representation. */
internal object MotoTripSpeedPolicy {
    private const val MAX_PLAUSIBLE_SPEED_MPS = 100f

    fun displayableSpeedKmh(speedMetersPerSecond: Float): Int? {
        if (!speedMetersPerSecond.isFinite() || speedMetersPerSecond < 0f ||
            speedMetersPerSecond > MAX_PLAUSIBLE_SPEED_MPS
        ) return null
        return (speedMetersPerSecond * 3.6f).toInt().coerceAtLeast(0)
    }
}
