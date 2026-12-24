package com.andrerinas.openheadunit.moto.trip

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Filters GPS segments before they contribute to the trip distance.
 *
 * It intentionally favours under-counting over adding large jumps caused by poor GPS reception.
 * This is a trip-computer estimate, not a certified vehicle odometer.
 */
internal object MotoTripDistancePolicy {
    data class Fix(
        val latitude: Double,
        val longitude: Double,
        val accuracyMeters: Float,
        val elapsedRealtimeNanos: Long
    )

    fun acceptedSegmentMeters(previous: Fix, current: Fix): Double? {
        if (!isValid(previous) || !isValid(current)) return null

        val elapsedNanos = current.elapsedRealtimeNanos - previous.elapsedRealtimeNanos
        if (elapsedNanos <= 0L || elapsedNanos > MAX_GAP_NANOS) return null

        if (previous.accuracyMeters > MAX_ACCURACY_METERS ||
            current.accuracyMeters > MAX_ACCURACY_METERS
        ) return null

        val distance = haversineMeters(
            previous.latitude, previous.longitude,
            current.latitude, current.longitude
        )
        if (!distance.isFinite() || distance > MAX_SEGMENT_METERS) return null

        val elapsedSeconds = elapsedNanos / NANOS_PER_SECOND
        if (elapsedSeconds <= 0.0) return null
        if (distance / elapsedSeconds > MAX_PLAUSIBLE_SPEED_MPS) return null

        val noiseThreshold = max(
            MIN_MOVEMENT_METERS,
            min(MAX_NOISE_THRESHOLD_METERS,
                (previous.accuracyMeters + current.accuracyMeters) * ACCURACY_NOISE_FACTOR)
        )
        if (distance < noiseThreshold) return null

        return distance
    }

    /**
     * True only when a segment is otherwise valid but is below the GPS-noise threshold.
     * The caller may keep its previous anchor in this case so small real movements can
     * accumulate across successive fixes instead of being discarded one sample at a time.
     */
    fun isNoiseOnlyRejection(previous: Fix, current: Fix): Boolean {
        if (!isValid(previous) || !isValid(current)) return false
        val elapsedNanos = current.elapsedRealtimeNanos - previous.elapsedRealtimeNanos
        if (elapsedNanos <= 0L || elapsedNanos > MAX_GAP_NANOS) return false
        if (previous.accuracyMeters > MAX_ACCURACY_METERS ||
            current.accuracyMeters > MAX_ACCURACY_METERS
        ) return false
        val distance = haversineMeters(
            previous.latitude, previous.longitude,
            current.latitude, current.longitude
        )
        if (!distance.isFinite() || distance > MAX_SEGMENT_METERS) return false
        val elapsedSeconds = elapsedNanos / NANOS_PER_SECOND
        if (elapsedSeconds <= 0.0 || distance / elapsedSeconds > MAX_PLAUSIBLE_SPEED_MPS) {
            return false
        }
        val noiseThreshold = max(
            MIN_MOVEMENT_METERS,
            min(MAX_NOISE_THRESHOLD_METERS,
                (previous.accuracyMeters + current.accuracyMeters) * ACCURACY_NOISE_FACTOR)
        )
        return distance < noiseThreshold
    }

    private fun isValid(fix: Fix): Boolean =
        fix.latitude.isFinite() && fix.longitude.isFinite() &&
            fix.latitude in -90.0..90.0 && fix.longitude in -180.0..180.0 &&
            fix.accuracyMeters.isFinite() && fix.accuracyMeters >= 0f &&
            fix.elapsedRealtimeNanos > 0L

    private fun haversineMeters(
        latitude1: Double,
        longitude1: Double,
        latitude2: Double,
        longitude2: Double
    ): Double {
        val lat1 = Math.toRadians(latitude1)
        val lat2 = Math.toRadians(latitude2)
        val deltaLat = lat2 - lat1
        val deltaLon = Math.toRadians(longitude2 - longitude1)
        val sinLat = sin(deltaLat / 2.0)
        val sinLon = sin(deltaLon / 2.0)
        // Floating-point rounding can move the haversine value a few ULPs outside
        // its mathematical [0, 1] range, especially for nearly antipodal coordinates.
        val a = (sinLat * sinLat + cos(lat1) * cos(lat2) * sinLon * sinLon)
            .coerceIn(0.0, 1.0)
        return EARTH_RADIUS_METERS * 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
    }

    private const val EARTH_RADIUS_METERS = 6_371_000.0
    private const val NANOS_PER_SECOND = 1_000_000_000.0
    private const val MAX_GAP_NANOS = 20_000_000_000L
    private const val MAX_ACCURACY_METERS = 35f
    private const val MAX_SEGMENT_METERS = 2_500.0
    private const val MAX_PLAUSIBLE_SPEED_MPS = 100.0
    private const val MIN_MOVEMENT_METERS = 2.5
    private const val MAX_NOISE_THRESHOLD_METERS = 5.0
    private const val ACCURACY_NOISE_FACTOR = 0.20
}
