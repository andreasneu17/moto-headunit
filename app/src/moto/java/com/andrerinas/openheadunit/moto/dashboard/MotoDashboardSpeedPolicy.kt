package com.andrerinas.openheadunit.moto.dashboard

/** Filters raw GPS speed before it is shown as a live dashboard value. */
internal object MotoDashboardSpeedPolicy {
    private const val MAX_ACCURACY_METERS = 35f
    private const val MAX_PLAUSIBLE_SPEED_MPS = 100f

    fun displayableSpeedKmh(speedMetersPerSecond: Float, accuracyMeters: Float?): Int? {
        if (!speedMetersPerSecond.isFinite() || speedMetersPerSecond < 0f ||
            speedMetersPerSecond > MAX_PLAUSIBLE_SPEED_MPS
        ) return null
        if (accuracyMeters == null || !accuracyMeters.isFinite() ||
            accuracyMeters < 0f || accuracyMeters > MAX_ACCURACY_METERS
        ) return null
        return (speedMetersPerSecond * 3.6f).toInt().coerceAtLeast(0)
    }
}
