package com.andrerinas.openheadunit.moto.trip

import org.junit.Assert.assertEquals
import org.junit.Test

class MotoTripAutoStartPolicyTest {
    @Test
    fun ignoresBriefLowSpeedGpsWobble() {
        val policy = MotoTripAutoStartPolicy()
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 0f, 1))
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 4f, 2))
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 0f, 3))
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 5f, 4))
    }

    @Test
    fun startsOnlyAfterSustainedAccurateMovement() {
        val policy = MotoTripAutoStartPolicy()
        for (second in 1L..4L) {
            assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 18f, second))
        }
        assertEquals(MotoTripAutoStartPolicy.Event.START, observe(policy, 18f, 5))
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 22f, 6))
    }

    @Test
    fun resetsCandidateAfterPoorAccuracyOrLongGap() {
        val policy = MotoTripAutoStartPolicy()
        for (second in 1L..3L) observe(policy, 18f, second)
        assertEquals(
            MotoTripAutoStartPolicy.Event.NONE,
            policy.observe(18f, 35f, 0.5f, 4_000_000_000L)
        )
        for (second in 5L..8L) {
            assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 18f, second))
        }
        assertEquals(MotoTripAutoStartPolicy.Event.START, observe(policy, 18f, 9))
    }

    @Test
    fun confirmsLongStopOnceAndAllowsNextTrip() {
        val policy = MotoTripAutoStartPolicy()
        for (second in 1L..5L) observe(policy, 18f, second)
        assertEquals(MotoTripAutoStartPolicy.Event.START, observe(policy, 18f, 6))
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 0f, 7))
        assertEquals(
            MotoTripAutoStartPolicy.Event.STOP_CONFIRMED,
            observe(policy, 0f, 37)
        )
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 0f, 38))
        for (second in 39L..42L) {
            assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 18f, second))
        }
        assertEquals(MotoTripAutoStartPolicy.Event.START, observe(policy, 18f, 43))
    }

    @Test
    fun doesNotConfirmStopUntilRiderHasMovedSinceReset() {
        val policy = MotoTripAutoStartPolicy()
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 0f, 1))
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 0f, 31))
        for (second in 32L..36L) observe(policy, 18f, second)
        assertEquals(MotoTripAutoStartPolicy.Event.START, observe(policy, 18f, 37))
        policy.reset() // Simulate the rider manually pausing while still at a traffic light.
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 0f, 38))
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 0f, 68))
    }

    @Test
    fun rejectsUnreliableSpeedAccuracy() {
        val policy = MotoTripAutoStartPolicy()
        assertEquals(
            MotoTripAutoStartPolicy.Event.NONE,
            policy.observe(20f, 5f, 5f, 1_000_000_000L)
        )
    }

    private fun observe(policy: MotoTripAutoStartPolicy, speedKmh: Float, second: Long) =
        policy.observe(speedKmh, 5f, 0.5f, second * 1_000_000_000L)
}
