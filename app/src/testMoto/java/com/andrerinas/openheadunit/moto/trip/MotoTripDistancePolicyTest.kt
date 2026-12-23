package com.andrerinas.openheadunit.moto.trip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MotoTripDistancePolicyTest {

    @Test
    fun distanceCountersAddOrdinaryMillimeterIncrements() {
        assertEquals(1_250L, MotoTripDistancePolicy.saturatedAddMillimeters(1_000L, 250L))
    }

    @Test
    fun distanceCountersSaturateInsteadOfWrappingAtLongMax() {
        assertEquals(
            Long.MAX_VALUE,
            MotoTripDistancePolicy.saturatedAddMillimeters(Long.MAX_VALUE - 10L, 11L)
        )
    }

    @Test
    fun distanceCountersClampCorruptedNegativeValues() {
        assertEquals(5L, MotoTripDistancePolicy.saturatedAddMillimeters(-1L, 5L))
        assertEquals(10L, MotoTripDistancePolicy.saturatedAddMillimeters(10L, -5L))
    }

    @Test
    fun acceptsPlausibleMovingSegment() {
        val previous = fix(latitude = 51.000000, elapsedSeconds = 10)
        val current = fix(latitude = 51.000060, elapsedSeconds = 12)

        val distance = MotoTripDistancePolicy.acceptedSegmentMeters(previous, current)

        org.junit.Assert.assertNotNull(distance)
        assertEquals(6.7, distance!!, 1.0)
    }

    @Test
    fun rejectsPoorAccuracy() {
        val previous = fix(latitude = 51.0, accuracy = 40f, elapsedSeconds = 10)
        val current = fix(latitude = 51.0001, accuracy = 8f, elapsedSeconds = 12)

        assertNull(MotoTripDistancePolicy.acceptedSegmentMeters(previous, current))
    }

    @Test
    fun rejectsLongGpsGapRatherThanDrawingStraightLineAcrossIt() {
        val previous = fix(latitude = 51.0, elapsedSeconds = 10)
        val current = fix(latitude = 51.001, elapsedSeconds = 45)

        assertNull(MotoTripDistancePolicy.acceptedSegmentMeters(previous, current))
    }

    @Test
    fun rejectsImpossibleJump() {
        val previous = fix(latitude = 51.0, elapsedSeconds = 10)
        val current = fix(latitude = 51.01, elapsedSeconds = 12)

        assertNull(MotoTripDistancePolicy.acceptedSegmentMeters(previous, current))
    }

    @Test
    fun acceptsSegmentAtMaximumGpsGapBoundary() {
        val previous = fix(latitude = 0.0, accuracy = 1f, elapsedSeconds = 10)
        val current = fix(latitude = 0.00009, accuracy = 1f, elapsedSeconds = 30)

        val distance = MotoTripDistancePolicy.acceptedSegmentMeters(previous, current)

        org.junit.Assert.assertNotNull(distance)
        assertEquals(10.0, distance!!, 1.0)
    }

    @Test
    fun rejectsSegmentJustBeyondMaximumGpsGapBoundary() {
        val previous = fix(latitude = 0.0, accuracy = 1f, elapsedSeconds = 10)
        val current = fix(latitude = 0.00009, accuracy = 1f, elapsedSeconds = 31)

        assertNull(MotoTripDistancePolicy.acceptedSegmentMeters(previous, current))
    }

    @Test
    fun acceptsSegmentAtMaximumPlausibleSpeedBoundary() {
        val previous = fix(latitude = 0.0, accuracy = 1f, elapsedSeconds = 10)
        // 0.017986 degrees of latitude is approximately 2,000 metres at the equator.
        val current = fix(latitude = 0.017986, accuracy = 1f, elapsedSeconds = 30)

        val distance = MotoTripDistancePolicy.acceptedSegmentMeters(previous, current)

        org.junit.Assert.assertNotNull(distance)
        assertEquals(2_000.0, distance!!, 2.0)
    }

    @Test
    fun rejectsSegmentJustBeyondMaximumPlausibleSpeedBoundary() {
        val previous = fix(latitude = 0.0, accuracy = 1f, elapsedSeconds = 10)
        val current = fix(latitude = 0.0180, accuracy = 1f, elapsedSeconds = 30)

        assertNull(MotoTripDistancePolicy.acceptedSegmentMeters(previous, current))
    }

    @Test
    fun rejectsStationaryNoiseBelowAccuracyThreshold() {
        val previous = fix(latitude = 51.0, elapsedSeconds = 10)
        val current = fix(latitude = 51.000005, elapsedSeconds = 12)

        assertNull(MotoTripDistancePolicy.acceptedSegmentMeters(previous, current))
    }

    @Test
    fun rejectsOutOfRangeCoordinates() {
        val previous = fix(latitude = 91.0, elapsedSeconds = 10)
        val current = fix(latitude = 51.0001, elapsedSeconds = 12)

        assertNull(MotoTripDistancePolicy.acceptedSegmentMeters(previous, current))
    }

    @Test
    fun rejectsNonMonotonicFixTimestamps() {
        val previous = fix(latitude = 51.0, elapsedSeconds = 12)
        val current = fix(latitude = 51.0001, elapsedSeconds = 10)

        assertNull(MotoTripDistancePolicy.acceptedSegmentMeters(previous, current))
    }

    @Test
    fun acceptsShortSegmentAcrossTheAntimeridian() {
        val previous = fix(latitude = 0.0, longitude = 179.999, elapsedSeconds = 10)
        val current = fix(latitude = 0.0, longitude = -179.999, elapsedSeconds = 15)

        val distance = MotoTripDistancePolicy.acceptedSegmentMeters(previous, current)

        org.junit.Assert.assertNotNull(distance)
        assertEquals(222.4, distance!!, 2.0)
    }

    @Test
    fun rejectsMalformedCoordinatesAndAccuracyValues() {
        val valid = fix(latitude = 51.0, elapsedSeconds = 10)

        assertNull(
            MotoTripDistancePolicy.acceptedSegmentMeters(
                valid.copy(longitude = 180.0001),
                fix(latitude = 51.0001, elapsedSeconds = 12)
            )
        )
        assertNull(
            MotoTripDistancePolicy.acceptedSegmentMeters(
                valid.copy(latitude = Double.NaN),
                fix(latitude = 51.0001, elapsedSeconds = 12)
            )
        )
        assertNull(
            MotoTripDistancePolicy.acceptedSegmentMeters(
                valid.copy(accuracyMeters = Float.NaN),
                fix(latitude = 51.0001, elapsedSeconds = 12)
            )
        )
        assertNull(
            MotoTripDistancePolicy.acceptedSegmentMeters(
                valid.copy(accuracyMeters = Float.POSITIVE_INFINITY),
                fix(latitude = 51.0001, elapsedSeconds = 12)
            )
        )
        assertNull(
            MotoTripDistancePolicy.acceptedSegmentMeters(
                valid.copy(accuracyMeters = -1f),
                fix(latitude = 51.0001, elapsedSeconds = 12)
            )
        )
    }

    @Test
    fun rejectsZeroMonotonicTimestamp() {
        val previous = fix(latitude = 51.0, elapsedSeconds = 0)
        val current = fix(latitude = 51.0001, elapsedSeconds = 2)

        assertNull(MotoTripDistancePolicy.acceptedSegmentMeters(previous, current))
    }


    @Test
    fun rejectsMovementBelowAccuracyDerivedNoiseThreshold() {
        // With 20 m accuracy on both fixes, the adaptive threshold is capped at 4 m.
        // A 3 m apparent movement is more likely GPS jitter than reliable travel.
        val previous = fix(latitude = 0.0, longitude = 0.0, accuracy = 20f, elapsedSeconds = 10)
        val current = fix(latitude = 0.0, longitude = 0.00002698, accuracy = 20f, elapsedSeconds = 12)

        assertNull(MotoTripDistancePolicy.acceptedSegmentMeters(previous, current))
    }

    @Test
    fun acceptsMovementAboveAccuracyDerivedNoiseThreshold() {
        // The same fix accuracy permits a segment clearly above the capped 4 m noise threshold.
        val previous = fix(latitude = 0.0, longitude = 0.0, accuracy = 20f, elapsedSeconds = 10)
        val current = fix(latitude = 0.0, longitude = 0.000037, accuracy = 20f, elapsedSeconds = 12)

        val distance = MotoTripDistancePolicy.acceptedSegmentMeters(previous, current)

        org.junit.Assert.assertNotNull(distance)
        assertEquals(4.1, distance!!, 0.2)
    }

    private fun fix(
        latitude: Double,
        longitude: Double = 7.0,
        accuracy: Float = 5f,
        elapsedSeconds: Long
    ) = MotoTripDistancePolicy.Fix(
        latitude = latitude,
        longitude = longitude,
        accuracyMeters = accuracy,
        elapsedRealtimeNanos = elapsedSeconds * 1_000_000_000L
    )
}
