package com.andrerinas.openheadunit.moto.trip

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotoTripLocationPolicyTest {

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
    fun rejectsFutureTimestampWhenSubtractionWouldOverflow() {
        assertFalse(
            MotoTripLocationPolicy.isUsableFix(
                accuracyMeters = 5f,
                fixElapsedRealtimeNanos = Long.MAX_VALUE,
                nowElapsedRealtimeNanos = 1L,
                latitude = 51.0,
                longitude = 7.0
            )
        )
    }

    @Test
    fun rejectsMalformedCoordinates() {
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
