package com.andrerinas.openheadunit.moto.trip

/**
 * Rejects stale or malformed GPS fixes before they can update the trip computer.
 *
 * LocationManager can deliver delayed fixes after a provider interruption. Keeping such a fix
 * as the previous point can create misleading speed data or bridge a period with no GPS signal.
 */
internal object MotoTripLocationPolicy {
    private const val MAX_ACCURACY_METERS = 35f
    private const val MAX_FIX_AGE_NANOS = 15_000_000_000L
    private const val MAX_FUTURE_OFFSET_NANOS = 1_000_000_000L

    fun isUsableFix(
        accuracyMeters: Float,
        fixElapsedRealtimeNanos: Long,
        nowElapsedRealtimeNanos: Long,
        latitude: Double,
        longitude: Double
    ): Boolean {
        if (!latitude.isFinite() || latitude !in -90.0..90.0 ||
            !longitude.isFinite() || longitude !in -180.0..180.0
        ) return false
        if (!accuracyMeters.isFinite() || accuracyMeters < 0f ||
            accuracyMeters > MAX_ACCURACY_METERS
        ) return false
        if (fixElapsedRealtimeNanos <= 0L || nowElapsedRealtimeNanos <= 0L) return false

        return if (fixElapsedRealtimeNanos > nowElapsedRealtimeNanos) {
            val futureOffset = try {
                java.lang.Math.subtractExact(fixElapsedRealtimeNanos, nowElapsedRealtimeNanos)
            } catch (_: ArithmeticException) {
                return false
            }
            futureOffset <= MAX_FUTURE_OFFSET_NANOS
        } else {
            nowElapsedRealtimeNanos - fixElapsedRealtimeNanos <= MAX_FIX_AGE_NANOS
        }
    }
}
