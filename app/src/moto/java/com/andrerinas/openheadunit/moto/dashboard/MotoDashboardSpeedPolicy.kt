package com.andrerinas.openheadunit.moto.dashboard

import com.andrerinas.openheadunit.moto.trip.MotoTripSpeedPolicy

/** Filters raw GPS speed before it is shown as a live dashboard value. */
internal object MotoDashboardSpeedPolicy {
    private const val MAX_ACCURACY_METERS = 35f

    fun displayableSpeedKmh(
        speedMetersPerSecond: Float,
        accuracyMeters: Float?,
        speedAccuracyMetersPerSecond: Float? = null
    ): Int? {
        if (accuracyMeters == null || !accuracyMeters.isFinite() ||
            accuracyMeters < 0f || accuracyMeters > MAX_ACCURACY_METERS
        ) return null
        return MotoTripSpeedPolicy.displayableSpeedKmh(speedMetersPerSecond, speedAccuracyMetersPerSecond)
    }
}
