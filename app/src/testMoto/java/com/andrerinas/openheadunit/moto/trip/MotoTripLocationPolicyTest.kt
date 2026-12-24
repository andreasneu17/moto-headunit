package com.andrerinas.openheadunit.moto.trip

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotoTripLocationPolicyTest {

    @Test
    fun rejectsOutOfOrderAndDuplicateCallbacks() {
        assertTrue(MotoTripLocationPolicy.isNewerThan(101L, 100L))
        assertFalse(MotoTripLocationPolicy.isNewerThan(100L, 100L))
        assertFalse(MotoTripLocationPolicy.isNewerThan(99L, 100L))
    }


    @Test
    fun newerInvalidFixStillAdvancesOrderingWatermark() {
        val ordering = MotoTripFixOrderingPolicy()
        assertTrue(ordering.accept(100L))
        // Quality is checked separately by the service; even an unusable newer fix is ordered.
        assertTrue(ordering.accept(120L))
        assertFalse(ordering.accept(110L))
        assertFalse(ordering.accept(120L))
        assertTrue(ordering.accept(121L))
    }

    @Test
    fun toleratedFutureFixDoesNotPushOrderingWatermarkAhead() {
        val ordering = MotoTripFixOrderingPolicy()

        assertTrue(ordering.accept(1_010L, nowElapsedRealtimeNanos = 1_000L))
        // A genuine fix from the current monotonic timeline must not be rejected just
        // because the preceding provider timestamp was slightly ahead of the clock.
        assertTrue(ordering.accept(1_005L, nowElapsedRealtimeNanos = 1_005L))
        assertFalse(ordering.accept(1_004L, nowElapsedRealtimeNanos = 1_006L))
    }

    @Test
    fun resetAllowsFreshProviderTimestampSequence() {
        val ordering = MotoTripFixOrderingPolicy()
        assertTrue(ordering.accept(500L))
        ordering.reset()
        assertTrue(ordering.accept(1L))
    }

    @Test
    fun resetBarrierRejectsCallbacksQueuedBeforeTripReset() {
        val ordering = MotoTripFixOrderingPolicy()
        ordering.accept(500L)
        ordering.reset(minimumElapsedRealtimeNanos = 1_000L)

        assertFalse(ordering.accept(999L))
        assertFalse(ordering.accept(1_000L))
        assertTrue(ordering.accept(1_001L))
    }

    @Test
    fun acceptsAccurateFreshFixAtAgeBoundary() {
        assertTrue(
            MotoTripLocationPolicy.isUsableFix(
                accuracyMeters = 35f,
                fixElapsedRealtimeNanos = 85_000_000_000L,
                nowElapsedRealtimeNanos = 100_000_000_000L,
                latitude = 51.0,
                longitude = 7.0
            )
        )
    }

    @Test
    fun rejectsStaleFixBeyondAgeBoundary() {
        assertFalse(
            MotoTripLocationPolicy.isUsableFix(
                accuracyMeters = 5f,
                fixElapsedRealtimeNanos = 84_999_999_999L,
                nowElapsedRealtimeNanos = 100_000_000_000L,
                latitude = 51.0,
                longitude = 7.0
            )
        )
    }

    @Test
    fun acceptsOnlySmallFutureTimestampSkew() {
        assertTrue(
            MotoTripLocationPolicy.isUsableFix(
                accuracyMeters = 5f,
                fixElapsedRealtimeNanos = 101_000_000_000L,
                nowElapsedRealtimeNanos = 100_000_000_000L,
                latitude = 51.0,
                longitude = 7.0
            )
        )
        assertFalse(
            MotoTripLocationPolicy.isUsableFix(
                accuracyMeters = 5f,
                fixElapsedRealtimeNanos = 101_000_000_001L,
                nowElapsedRealtimeNanos = 100_000_000_000L,
                latitude = 51.0,
                longitude = 7.0
            )
        )
    }

    @Test
    fun rejectsExtremeMalformedMonotonicTimestampsWithoutOverflow() {
        assertFalse(
            MotoTripLocationPolicy.isUsableFix(
                accuracyMeters = 5f,
                fixElapsedRealtimeNanos = Long.MIN_VALUE,
                nowElapsedRealtimeNanos = 100_000_000_000L,
                latitude = 51.0,
                longitude = 7.0
            )
        )
        assertFalse(
            MotoTripLocationPolicy.isUsableFix(
                accuracyMeters = 5f,
                fixElapsedRealtimeNanos = Long.MAX_VALUE,
                nowElapsedRealtimeNanos = 100_000_000_000L,
                latitude = 51.0,
                longitude = 7.0
            )
        )
        assertFalse(
            MotoTripLocationPolicy.isUsableFix(
                accuracyMeters = 5f,
                fixElapsedRealtimeNanos = 1L,
                nowElapsedRealtimeNanos = Long.MAX_VALUE,
                latitude = 51.0,
                longitude = 7.0
            )
        )
    }

    @Test
    fun rejectsInvalidCoordinatesEvenWhenFixAccuracyAndAgeAreValid() {
        val now = 100_000_000_000L
        assertFalse(
            MotoTripLocationPolicy.isUsableFix(
                accuracyMeters = 5f,
                fixElapsedRealtimeNanos = 99_000_000_000L,
                nowElapsedRealtimeNanos = now,
                latitude = Double.NaN,
                longitude = 7.0
            )
        )
        assertFalse(
            MotoTripLocationPolicy.isUsableFix(
                accuracyMeters = 5f,
                fixElapsedRealtimeNanos = 99_000_000_000L,
                nowElapsedRealtimeNanos = now,
                latitude = 91.0,
                longitude = 7.0
            )
        )
        assertFalse(
            MotoTripLocationPolicy.isUsableFix(
                accuracyMeters = 5f,
                fixElapsedRealtimeNanos = 99_000_000_000L,
                nowElapsedRealtimeNanos = now,
                latitude = 51.0,
                longitude = Double.POSITIVE_INFINITY
            )
        )
        assertFalse(
            MotoTripLocationPolicy.isUsableFix(
                accuracyMeters = 5f,
                fixElapsedRealtimeNanos = 99_000_000_000L,
                nowElapsedRealtimeNanos = now,
                latitude = 51.0,
                longitude = -181.0
            )
        )
        assertTrue(
            MotoTripLocationPolicy.isUsableFix(
                accuracyMeters = 5f,
                fixElapsedRealtimeNanos = 99_000_000_000L,
                nowElapsedRealtimeNanos = now,
                latitude = 90.0,
                longitude = 180.0
            )
        )
    }

    @Test
    fun rejectsOmittedCoordinatesInsteadOfAssumingNullIsland() {
        assertFalse(
            MotoTripLocationPolicy.isUsableFix(
                accuracyMeters = 5f,
                fixElapsedRealtimeNanos = 99_000_000_000L,
                nowElapsedRealtimeNanos = 100_000_000_000L
            )
        )
    }

    @Test
    fun rejectsInvalidAccuracyAndMissingTimestamps() {
        val now = 100_000_000_000L
        assertFalse(MotoTripLocationPolicy.isUsableFix(Float.NaN, 99_000_000_000L, now, 51.0, 7.0))
        assertFalse(MotoTripLocationPolicy.isUsableFix(Float.POSITIVE_INFINITY, 99_000_000_000L, now, 51.0, 7.0))
        assertFalse(MotoTripLocationPolicy.isUsableFix(-1f, 99_000_000_000L, now, 51.0, 7.0))
        assertFalse(MotoTripLocationPolicy.isUsableFix(35.1f, 99_000_000_000L, now, 51.0, 7.0))
        assertFalse(MotoTripLocationPolicy.isUsableFix(5f, 0L, now, 51.0, 7.0))
        assertFalse(MotoTripLocationPolicy.isUsableFix(5f, 99_000_000_000L, 0L, 51.0, 7.0))
    }
}
