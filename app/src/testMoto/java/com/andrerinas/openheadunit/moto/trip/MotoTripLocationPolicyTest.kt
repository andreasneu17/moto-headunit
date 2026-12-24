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
    fun acceptsAccurateFreshFixAtAgeBoundary() {
        assertTrue(
            MotoTripLocationPolicy.isUsableFix(
                accuracyMeters = 35f,
                fixElapsedRealtimeNanos = 85_000_000_000L,
                nowElapsedRealtimeNanos = 100_000_000_000L
            )
        )
    }

    @Test
    fun rejectsStaleFixBeyondAgeBoundary() {
        assertFalse(
            MotoTripLocationPolicy.isUsableFix(
                accuracyMeters = 5f,
                fixElapsedRealtimeNanos = 84_999_999_999L,
                nowElapsedRealtimeNanos = 100_000_000_000L
            )
        )
    }

    @Test
    fun acceptsOnlySmallFutureTimestampSkew() {
        assertTrue(
            MotoTripLocationPolicy.isUsableFix(
                accuracyMeters = 5f,
                fixElapsedRealtimeNanos = 101_000_000_000L,
                nowElapsedRealtimeNanos = 100_000_000_000L
            )
        )
        assertFalse(
            MotoTripLocationPolicy.isUsableFix(
                accuracyMeters = 5f,
                fixElapsedRealtimeNanos = 101_000_000_001L,
                nowElapsedRealtimeNanos = 100_000_000_000L
            )
        )
    }

    @Test
    fun rejectsInvalidAccuracyAndMissingTimestamps() {
        val now = 100_000_000_000L
        assertFalse(MotoTripLocationPolicy.isUsableFix(Float.NaN, 99_000_000_000L, now))
        assertFalse(MotoTripLocationPolicy.isUsableFix(Float.POSITIVE_INFINITY, 99_000_000_000L, now))
        assertFalse(MotoTripLocationPolicy.isUsableFix(-1f, 99_000_000_000L, now))
        assertFalse(MotoTripLocationPolicy.isUsableFix(35.1f, 99_000_000_000L, now))
        assertFalse(MotoTripLocationPolicy.isUsableFix(5f, 0L, now))
        assertFalse(MotoTripLocationPolicy.isUsableFix(5f, 99_000_000_000L, 0L))
    }
}
