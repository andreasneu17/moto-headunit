package com.andrerinas.openheadunit.moto.weather

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotoWeatherCachePolicyTest {

    @Test
    fun acceptsCacheYoungerThanTtl() {
        assertTrue(MotoWeatherCachePolicy.isFresh(10_000L, 39_999L, 30_000L))
    }

    @Test
    fun expiresCacheAtTtlBoundary() {
        assertFalse(MotoWeatherCachePolicy.isFresh(10_000L, 40_000L, 30_000L))
    }

    @Test
    fun rejectsCacheWhenDeviceClockMovesBackwards() {
        assertFalse(MotoWeatherCachePolicy.isFresh(40_000L, 10_000L, 30_000L))
    }

    @Test
    fun rejectsMissingTimestampAndInvalidTtl() {
        assertFalse(MotoWeatherCachePolicy.isFresh(0L, 10_000L, 30_000L))
        assertFalse(MotoWeatherCachePolicy.isFresh(10_000L, 40_000L, 0L))
    }

    @Test
    fun acceptsRecentMonotonicLocationFix() {
        assertTrue(MotoWeatherCachePolicy.isRecentLocationFix(
            fixElapsedNanos = 10_000L,
            nowElapsedNanos = 20_000L,
            maxAgeNanos = 10_000L
        ))
    }

    @Test
    fun rejectsFutureMissingAndStaleLocationFixes() {
        assertFalse(MotoWeatherCachePolicy.isRecentLocationFix(0L, 20_000L, 10_000L))
        assertFalse(MotoWeatherCachePolicy.isRecentLocationFix(21_000L, 20_000L, 10_000L))
        assertFalse(MotoWeatherCachePolicy.isRecentLocationFix(1L, 20_000L, 10_000L))
    }

    @Test
    fun rejectsBackwardsTimestampsAtLongBoundaries() {
        assertFalse(MotoWeatherCachePolicy.isRecentLocationFix(
            fixElapsedNanos = Long.MIN_VALUE,
            nowElapsedNanos = Long.MAX_VALUE,
            maxAgeNanos = Long.MAX_VALUE
        ))
        assertFalse(MotoWeatherCachePolicy.isRecentLocationFix(
            fixElapsedNanos = Long.MAX_VALUE,
            nowElapsedNanos = 1L,
            maxAgeNanos = Long.MAX_VALUE
        ))
    }
}
