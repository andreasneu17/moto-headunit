package com.andrerinas.openheadunit.moto.weather

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotoWeatherCachePolicyTest {
    @Test
    fun acceptsForecastTimestampsWithinSupportedCalendarRange() {
        assertTrue(MotoWeatherCachePolicy.isValidForecastTimestamp(946_684_800L))
        assertTrue(MotoWeatherCachePolicy.isValidForecastTimestamp(4_102_444_799L))
    }

    @Test
    fun rejectsForecastTimestampsOutsideSupportedCalendarRange() {
        assertFalse(MotoWeatherCachePolicy.isValidForecastTimestamp(0L))
        assertFalse(MotoWeatherCachePolicy.isValidForecastTimestamp(946_684_799L))
        assertFalse(MotoWeatherCachePolicy.isValidForecastTimestamp(4_102_444_800L))
        assertFalse(MotoWeatherCachePolicy.isValidForecastTimestamp(Long.MIN_VALUE))
        assertFalse(MotoWeatherCachePolicy.isValidForecastTimestamp(Long.MAX_VALUE))
    }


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
    fun acceptsOnlyFiniteCoordinatesWithKnownBoundedAccuracy() {
        assertTrue(MotoWeatherCachePolicy.isUsableLocation(
            latitude = 51.45,
            longitude = 7.01,
            hasAccuracy = true,
            accuracyMeters = 25f,
            maxAccuracyMeters = 1_000f
        ))
        assertFalse(MotoWeatherCachePolicy.isUsableLocation(
            latitude = 51.45,
            longitude = 7.01,
            hasAccuracy = false,
            accuracyMeters = 0f,
            maxAccuracyMeters = 1_000f
        ))
        assertFalse(MotoWeatherCachePolicy.isUsableLocation(
            latitude = Double.NaN,
            longitude = 7.01,
            hasAccuracy = true,
            accuracyMeters = 25f,
            maxAccuracyMeters = 1_000f
        ))
        assertFalse(MotoWeatherCachePolicy.isUsableLocation(
            latitude = 91.0,
            longitude = 7.01,
            hasAccuracy = true,
            accuracyMeters = 25f,
            maxAccuracyMeters = 1_000f
        ))
        assertFalse(MotoWeatherCachePolicy.isUsableLocation(
            latitude = 51.45,
            longitude = 7.01,
            hasAccuracy = true,
            accuracyMeters = Float.NaN,
            maxAccuracyMeters = 1_000f
        ))
        assertFalse(MotoWeatherCachePolicy.isUsableLocation(
            latitude = 51.45,
            longitude = 7.01,
            hasAccuracy = true,
            accuracyMeters = 1_001f,
            maxAccuracyMeters = 1_000f
        ))
        assertFalse(MotoWeatherCachePolicy.isUsableLocation(
            latitude = 51.45,
            longitude = Double.POSITIVE_INFINITY,
            hasAccuracy = true,
            accuracyMeters = 25f,
            maxAccuracyMeters = 1_000f
        ))
        assertFalse(MotoWeatherCachePolicy.isUsableLocation(
            latitude = 51.45,
            longitude = -181.0,
            hasAccuracy = true,
            accuracyMeters = 25f,
            maxAccuracyMeters = 1_000f
        ))
        assertFalse(MotoWeatherCachePolicy.isUsableLocation(
            latitude = 51.45,
            longitude = 7.01,
            hasAccuracy = true,
            accuracyMeters = -1f,
            maxAccuracyMeters = 1_000f
        ))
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
