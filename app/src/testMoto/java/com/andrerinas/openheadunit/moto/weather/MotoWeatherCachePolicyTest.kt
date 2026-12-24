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
}
