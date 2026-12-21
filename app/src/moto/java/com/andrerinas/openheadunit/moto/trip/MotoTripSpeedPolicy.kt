package com.andrerinas.openheadunit.moto.trip

/** Converts credible instantaneous GPS speeds to the trip computer's km/h representation. */
internal object MotoTripSpeedPolicy {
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
        return (speedMetersPerSecond * 3.6f).toInt().coerceAtLeast(0)
    }
}
