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

    /** Reject callbacks that arrive older than the last accepted monotonic GPS fix. */
    fun isNewerThan(candidateElapsedRealtimeNanos: Long, previousElapsedRealtimeNanos: Long): Boolean =
        candidateElapsedRealtimeNanos > previousElapsedRealtimeNanos

    fun isUsableFix(
        accuracyMeters: Float,
        fixElapsedRealtimeNanos: Long,
        nowElapsedRealtimeNanos: Long
    ): Boolean {
        if (!accuracyMeters.isFinite() || accuracyMeters < 0f ||
            accuracyMeters > MAX_ACCURACY_METERS
        ) return false
        if (fixElapsedRealtimeNanos <= 0L || nowElapsedRealtimeNanos <= 0L) return false

        return if (fixElapsedRealtimeNanos > nowElapsedRealtimeNanos) {
            // Compare after subtracting the small allowance from the positive fix timestamp.
            // This avoids overflow if a malformed timestamp is close to Long.MAX_VALUE.
            fixElapsedRealtimeNanos - MAX_FUTURE_OFFSET_NANOS <= nowElapsedRealtimeNanos
        } else {
            nowElapsedRealtimeNanos - fixElapsedRealtimeNanos <= MAX_FIX_AGE_NANOS
        }
    }
}
