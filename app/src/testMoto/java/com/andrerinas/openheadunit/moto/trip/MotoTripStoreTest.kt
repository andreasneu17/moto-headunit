package com.andrerinas.openheadunit.moto.trip

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotoTripStoreTest {

    @Test
    fun bootMarkersPreferAvailableSystemBootCounters() {
        assertTrue(MotoTripStore.bootMarkersMatch(
            storedCount = 12L, liveCount = 12L,
            storedEpoch = 1_700_000_000_000L, currentEpoch = 1_700_000_000_000L
        ))
        assertFalse(MotoTripStore.bootMarkersMatch(
            storedCount = 12L, liveCount = 13L,
            storedEpoch = 1_700_000_000_000L, currentEpoch = 1_700_000_000_000L
        ))
    }

    @Test
    fun bootMarkersFallBackToEpochWhenCounterIsUnavailable() {
        assertTrue(MotoTripStore.bootMarkersMatch(
            storedCount = -1L, liveCount = 12L,
            storedEpoch = 1_700_000_000_000L, currentEpoch = 1_700_000_000_001L
        ))
        assertFalse(MotoTripStore.bootMarkersMatch(
            storedCount = 12L, liveCount = -1L,
            storedEpoch = 1_700_000_000_000L, currentEpoch = 1_700_000_120_000L
        ))
        assertFalse(MotoTripStore.bootMarkersMatch(
            storedCount = -1L, liveCount = -1L,
            storedEpoch = 0L, currentEpoch = 1_700_000_000_000L
        ))
    }

    @Test
    fun acceptsBootEpochsWithinTheClockTolerance() {
        val current = 1_700_000_000_000L
        assertTrue(MotoTripStore.bootEpochMatches(current, current))
        assertTrue(MotoTripStore.bootEpochMatches(current + 119_999L, current))
        assertTrue(MotoTripStore.bootEpochMatches(current - 119_999L, current))
    }

    @Test
    fun rejectsBootEpochsAtOrBeyondTheClockTolerance() {
        val current = 1_700_000_000_000L
        assertFalse(MotoTripStore.bootEpochMatches(current + 120_000L, current))
        assertFalse(MotoTripStore.bootEpochMatches(current - 120_000L, current))
        assertFalse(MotoTripStore.bootEpochMatches(current + 120_001L, current))
    }

    @Test
    fun rejectsMissingOrNonPositiveBootEpochs() {
        assertFalse(MotoTripStore.bootEpochMatches(0L, 1_700_000_000_000L))
        assertFalse(MotoTripStore.bootEpochMatches(-1L, 1_700_000_000_000L))
        assertFalse(MotoTripStore.bootEpochMatches(1_700_000_000_000L, 0L))
    }

    @Test
    fun rejectsExtremePositiveBootEpochDifferences() {
        assertFalse(MotoTripStore.bootEpochMatches(Long.MIN_VALUE, 1L))
        assertFalse(MotoTripStore.bootEpochMatches(1L, Long.MAX_VALUE))
    }
}
