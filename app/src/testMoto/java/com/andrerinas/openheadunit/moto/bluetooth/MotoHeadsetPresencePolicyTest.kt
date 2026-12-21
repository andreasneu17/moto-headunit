package com.andrerinas.openheadunit.moto.bluetooth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotoHeadsetPresencePolicyTest {

    @Test
    fun acceptsPresenceFromCurrentBoot() {
        assertTrue(MotoHeadsetPresencePolicy.isNearby(
            blePresent = true,
            eventElapsedMillis = 10_000L,
            eventBootCount = 8L,
            nowElapsedMillis = 15_000L,
            currentBootCount = 8L
        ))
    }

    @Test
    fun rejectsPresenceFromPreviousBoot() {
        assertFalse(MotoHeadsetPresencePolicy.isNearby(
            blePresent = true,
            eventElapsedMillis = 10_000L,
            eventBootCount = 7L,
            nowElapsedMillis = 15_000L,
            currentBootCount = 8L
        ))
    }

    @Test
    fun rejectsMissingOrFutureTimestamps() {
        assertFalse(MotoHeadsetPresencePolicy.isNearby(true, 0L, 8L, 15_000L, 8L))
        assertFalse(MotoHeadsetPresencePolicy.isNearby(true, 20_000L, 8L, 15_000L, 8L))
        assertFalse(MotoHeadsetPresencePolicy.isNearby(true, 10_000L, 8L, 0L, 8L))
    }

    @Test
    fun canUseMonotonicTimestampWhenBootCountIsUnavailable() {
        assertTrue(MotoHeadsetPresencePolicy.isNearby(true, 10_000L, -1L, 15_000L, -1L))
    }

    @Test
    fun rejectsFalsePresenceRegardlessOfTimestamp() {
        assertFalse(MotoHeadsetPresencePolicy.isNearby(false, 10_000L, 8L, 15_000L, 8L))
    }
}
