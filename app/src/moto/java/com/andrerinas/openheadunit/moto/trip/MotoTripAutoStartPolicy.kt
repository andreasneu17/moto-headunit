package com.andrerinas.openheadunit.moto.trip

/**
 * Requires sustained, accurately measured movement before an automatic trip start.
 *
 * A low-speed GPS wobble (for example 0 -> 4 -> 0 km/h) cannot start a trip. A confirmed
 * stationary period is also exposed so a rider's manual pause can be lifted only after a
 * genuine stop, not while waiting at a red light during an active trip.
 */
internal class MotoTripAutoStartPolicy {
    enum class Event { NONE, START, STOP_CONFIRMED }

    private var movingFixes = 0
    private var movingSinceMillis = 0L
    private var previousMovingFixMillis = 0L
    private var stationarySinceMillis = 0L
    private var previousStationaryFixMillis = 0L
    private var stopReported = false
    private var started = false
    private var hasMovedSinceReset = false

    fun observe(
        speedKmh: Float?,
        accuracyMeters: Float,
        speedAccuracyMetersPerSecond: Float?,
        fixElapsedRealtimeNanos: Long
    ): Event {
        val fixMillis = fixElapsedRealtimeNanos / NANOS_PER_MILLI
        val valid = speedKmh != null && speedKmh.isFinite() &&
            speedKmh in 0f..MAX_SPEED_KMH &&
            accuracyMeters.isFinite() && accuracyMeters in 0f..MAX_POSITION_ACCURACY_METERS &&
            (speedAccuracyMetersPerSecond == null ||
                (speedAccuracyMetersPerSecond.isFinite() &&
                    speedAccuracyMetersPerSecond >= 0f &&
                    speedAccuracyMetersPerSecond <= MAX_SPEED_ACCURACY_MPS)) &&
            fixMillis > 0L
        if (!valid) {
            resetMovingCandidate()
            stationarySinceMillis = 0L
            previousStationaryFixMillis = 0L
            // Once a stop has been reported, GPS loss must not report it again.
            return Event.NONE
        }

        val speed = speedKmh!!
        if (speed <= STOPPED_SPEED_KMH) {
            resetMovingCandidate()
            if (stationarySinceMillis == 0L ||
                fixMillis <= previousStationaryFixMillis ||
                fixMillis - previousStationaryFixMillis > MAX_FIX_GAP_MS
            ) {
                // A long gap cannot prove that the rider stayed stopped throughout it.
                stationarySinceMillis = fixMillis
            }
            previousStationaryFixMillis = fixMillis
            if (hasMovedSinceReset && !stopReported &&
                fixMillis - stationarySinceMillis >= STOP_CONFIRMATION_MS
            ) {
                stopReported = true
                started = false
                return Event.STOP_CONFIRMED
            }
            return Event.NONE
        }

        stationarySinceMillis = 0L
        previousStationaryFixMillis = 0L
        if (speed < START_SPEED_KMH) {
            // Low-speed roll or GPS wobble is not a new trip; retain the already
            // reported-stop latch until movement crosses the actual start threshold.
            resetMovingCandidate()
            return Event.NONE
        }

        stopReported = false
        hasMovedSinceReset = true
        if (started) return Event.NONE
        if (previousMovingFixMillis == 0L ||
            fixMillis <= previousMovingFixMillis ||
            fixMillis - previousMovingFixMillis > MAX_FIX_GAP_MS
        ) {
            movingFixes = 1
            movingSinceMillis = fixMillis
        } else {
            movingFixes++
        }
        previousMovingFixMillis = fixMillis

        if (movingFixes >= REQUIRED_MOVING_FIXES &&
            fixMillis - movingSinceMillis >= MIN_MOVING_DURATION_MS
        ) {
            started = true
            return Event.START
        }
        return Event.NONE
    }

    fun reset() {
        movingFixes = 0
        movingSinceMillis = 0L
        previousMovingFixMillis = 0L
        stationarySinceMillis = 0L
        previousStationaryFixMillis = 0L
        stopReported = false
        started = false
        hasMovedSinceReset = false
    }

    private fun resetMovingCandidate() {
        movingFixes = 0
        movingSinceMillis = 0L
        previousMovingFixMillis = 0L
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
        const val STOPPED_SPEED_KMH = 3f
        const val START_SPEED_KMH = 8f
        const val MAX_POSITION_ACCURACY_METERS = 20f
        const val MAX_SPEED_ACCURACY_MPS = 2.5f
        const val MAX_SPEED_KMH = 360f
        const val REQUIRED_MOVING_FIXES = 5
        const val MIN_MOVING_DURATION_MS = 4_000L
        const val MAX_FIX_GAP_MS = 2_500L
        const val STOP_CONFIRMATION_MS = 30_000L
    }
}
