package com.andrerinas.openheadunit.moto.trip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MotoTripDistancePolicyTest {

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
    fun acceptsExactMaximumAccuracyAndRejectsAnythingBeyondIt() {
        val previous = fix(latitude = 51.0, accuracy = 35f, elapsedSeconds = 10)
        val accepted = fix(latitude = 51.0001, accuracy = 35f, elapsedSeconds = 12)
        val rejected = accepted.copy(accuracyMeters = 35.01f)

        org.junit.Assert.assertNotNull(
            MotoTripDistancePolicy.acceptedSegmentMeters(previous, accepted)
        )
        assertNull(MotoTripDistancePolicy.acceptedSegmentMeters(previous, rejected))
    }

    @Test
    fun rejectsLongGpsGapRatherThanDrawingStraightLineAcrossIt() {
        val previous = fix(latitude = 51.0, elapsedSeconds = 10)
        val current = fix(latitude = 51.001, elapsedSeconds = 45)

        assertNull(MotoTripDistancePolicy.acceptedSegmentMeters(previous, current))
    }

    @Test
    fun acceptsExactMaximumGpsGapButRejectsAnythingLonger() {
        val previous = fix(latitude = 51.0, elapsedSeconds = 10)
        val withinGap = fix(latitude = 51.0001, elapsedSeconds = 30)
        val beyondGap = withinGap.copy(elapsedRealtimeNanos = withinGap.elapsedRealtimeNanos + 1L)

        org.junit.Assert.assertNotNull(
            MotoTripDistancePolicy.acceptedSegmentMeters(previous, withinGap)
        )
        assertNull(MotoTripDistancePolicy.acceptedSegmentMeters(previous, beyondGap))
    }

    @Test
    fun rejectsImpossibleJump() {
        val previous = fix(latitude = 51.0, elapsedSeconds = 10)
        val current = fix(latitude = 51.01, elapsedSeconds = 12)

        assertNull(MotoTripDistancePolicy.acceptedSegmentMeters(previous, current))
    }

    @Test
    fun rejectsStationaryNoiseBelowAccuracyThreshold() {
        val previous = fix(latitude = 51.0, elapsedSeconds = 10)
        val current = fix(latitude = 51.000005, elapsedSeconds = 12)

        assertNull(MotoTripDistancePolicy.acceptedSegmentMeters(previous, current))
    }

    @Test
    fun rejectsSmallGpsDriftButKeepsSlowRollingMovement() {
        val previous = fix(latitude = 51.0, elapsedSeconds = 10)
        val smallDrift = fix(latitude = 51.000018, elapsedSeconds = 12)
        val slowMovement = fix(latitude = 51.000025, elapsedSeconds = 12)

        assertNull(MotoTripDistancePolicy.acceptedSegmentMeters(previous, smallDrift))
        org.junit.Assert.assertNotNull(
            MotoTripDistancePolicy.acceptedSegmentMeters(previous, slowMovement)
        )
    }

    @Test
    fun identifiesNoiseOnlySegmentsSoMovementCanAccumulateFromStableAnchor() {
        val anchor = fix(latitude = 51.0, elapsedSeconds = 10)
        val smallStep = fix(latitude = 51.000009, elapsedSeconds = 12)
        val cumulativeMovement = fix(latitude = 51.000030, elapsedSeconds = 16)

        assertNull(MotoTripDistancePolicy.acceptedSegmentMeters(anchor, smallStep))
        org.junit.Assert.assertEquals(
            true,
            MotoTripDistancePolicy.isNoiseOnlyRejection(anchor, smallStep)
        )
        org.junit.Assert.assertNotNull(
            MotoTripDistancePolicy.acceptedSegmentMeters(anchor, cumulativeMovement)
        )
        org.junit.Assert.assertEquals(
            false,
            MotoTripDistancePolicy.isNoiseOnlyRejection(anchor, cumulativeMovement)
        )
    }

    @Test
    fun classifiesOnlyNoiseRejectionsAsAccumulationCandidates() {
        val valid = fix(latitude = 51.0, elapsedSeconds = 10)
        val poorAccuracy = fix(latitude = 51.0001, accuracy = 40f, elapsedSeconds = 12)
        val longGap = fix(latitude = 51.0001, elapsedSeconds = 40)
        val impossibleJump = fix(latitude = 51.01, elapsedSeconds = 12)
        val smallNoise = fix(latitude = 51.000009, elapsedSeconds = 12)

        org.junit.Assert.assertFalse(
            MotoTripDistancePolicy.isNoiseOnlyRejection(valid, poorAccuracy)
        )
        org.junit.Assert.assertFalse(
            MotoTripDistancePolicy.isNoiseOnlyRejection(valid, longGap)
        )
        org.junit.Assert.assertFalse(
            MotoTripDistancePolicy.isNoiseOnlyRejection(valid, impossibleJump)
        )
        org.junit.Assert.assertTrue(
            MotoTripDistancePolicy.isNoiseOnlyRejection(valid, smallNoise)
        )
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
    fun rejectsTimestampMovingBackwardsAcrossLongRange() {
        val previous = fix(latitude = 51.0, elapsedSeconds = 1).copy(
            elapsedRealtimeNanos = Long.MAX_VALUE
        )
        val current = fix(latitude = 51.0001, elapsedSeconds = 2).copy(
            elapsedRealtimeNanos = 1L
        )

        assertNull(MotoTripDistancePolicy.acceptedSegmentMeters(previous, current))
        org.junit.Assert.assertFalse(
            MotoTripDistancePolicy.isNoiseOnlyRejection(previous, current)
        )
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
    fun rejectsNearlyAntipodalCoordinatesWithoutNumericalInstability() {
        val previous = fix(latitude = 89.999999, longitude = 0.0, elapsedSeconds = 10)
        val current = fix(latitude = -89.999999, longitude = 179.999999, elapsedSeconds = 12)

        assertNull(MotoTripDistancePolicy.acceptedSegmentMeters(previous, current))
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
