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
    fun longGapRestartsTheMovingFixWindow() {
        val policy = MotoTripAutoStartPolicy()
        for (second in 1L..3L) {
            assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 18f, second))
        }
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 10f, 10))
        for (second in 11L..13L) {
            assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 18f, second))
        }
        assertEquals(MotoTripAutoStartPolicy.Event.START, observe(policy, 18f, 14))
    }

    @Test
    fun backwardsTimestampCannotCompleteMovingFixWindow() {
        val policy = MotoTripAutoStartPolicy()
        for (second in 3L..5L) {
            assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 18f, second))
        }
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 18f, 2))
        for (second in 3L..5L) {
            assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 18f, second))
        }
        assertEquals(MotoTripAutoStartPolicy.Event.START, observe(policy, 18f, 6))
    }

    @Test
    fun confirmsLongStopOnceAndAllowsNextTrip() {
        val policy = MotoTripAutoStartPolicy()
        for (second in 1L..4L) observe(policy, 18f, second)
        assertEquals(MotoTripAutoStartPolicy.Event.START, observe(policy, 18f, 5))
        for (second in 6L..36L) {
            val event = observe(policy, 0f, second)
            if (second < 36L) {
                assertEquals(MotoTripAutoStartPolicy.Event.NONE, event)
            } else {
                assertEquals(MotoTripAutoStartPolicy.Event.STOP_CONFIRMED, event)
            }
        }
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 0f, 37))
        for (second in 39L..42L) {
            assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 18f, second))
        }
        assertEquals(MotoTripAutoStartPolicy.Event.START, observe(policy, 18f, 43))
    }

    @Test
    fun longGapDuringStationaryPeriodRestartsStopConfirmationWindow() {
        val policy = MotoTripAutoStartPolicy()
        for (second in 1L..4L) observe(policy, 18f, second)
        assertEquals(MotoTripAutoStartPolicy.Event.START, observe(policy, 18f, 5))
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 0f, 6))
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 0f, 7))
        for (second in 40L..70L) {
            val event = observe(policy, 0f, second)
            if (second < 70L) {
                assertEquals(MotoTripAutoStartPolicy.Event.NONE, event)
            } else {
                assertEquals(MotoTripAutoStartPolicy.Event.STOP_CONFIRMED, event)
            }
        }
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 0f, 71))
    }

    @Test
    fun doesNotReportTheSameStopAgainAfterGpsGapOrInvalidFix() {
        val policy = MotoTripAutoStartPolicy()
        for (second in 1L..4L) observe(policy, 18f, second)
        assertEquals(MotoTripAutoStartPolicy.Event.START, observe(policy, 18f, 5))
        for (second in 6L..36L) {
            val event = observe(policy, 0f, second)
            if (second < 36L) assertEquals(MotoTripAutoStartPolicy.Event.NONE, event)
            else assertEquals(MotoTripAutoStartPolicy.Event.STOP_CONFIRMED, event)
        }

        assertEquals(
            MotoTripAutoStartPolicy.Event.NONE,
            policy.observe(null, 5f, null, 70_000_000_000L)
        )
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 0f, 71))
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 0f, 102))
    }

    @Test
    fun doesNotConfirmStopUntilRiderHasMovedSinceReset() {
        val policy = MotoTripAutoStartPolicy()
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 0f, 1))
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 0f, 31))
        for (second in 32L..35L) observe(policy, 18f, second)
        assertEquals(MotoTripAutoStartPolicy.Event.START, observe(policy, 18f, 36))
        policy.reset() // Simulate the rider manually pausing while still at a traffic light.
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 0f, 38))
        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 0f, 68))
    }

    @Test
    fun lowSpeedWobbleAfterConfirmedStopDoesNotRearmStopEvent() {
        val policy = MotoTripAutoStartPolicy()
        for (second in 1L..4L) observe(policy, 18f, second)
        assertEquals(MotoTripAutoStartPolicy.Event.START, observe(policy, 18f, 5))
        for (second in 6L..36L) {
            val event = observe(policy, 0f, second)
            if (second == 36L) {
                assertEquals(MotoTripAutoStartPolicy.Event.STOP_CONFIRMED, event)
            } else {
                assertEquals(MotoTripAutoStartPolicy.Event.NONE, event)
            }
        }

        assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 4f, 37))
        for (second in 38L..68L) {
            assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 0f, second))
        }

        for (second in 69L..72L) {
            assertEquals(MotoTripAutoStartPolicy.Event.NONE, observe(policy, 18f, second))
        }
        assertEquals(MotoTripAutoStartPolicy.Event.START, observe(policy, 18f, 73))
        for (second in 74L..104L) {
            val event = observe(policy, 0f, second)
            if (second == 104L) {
                assertEquals(MotoTripAutoStartPolicy.Event.STOP_CONFIRMED, event)
            } else {
                assertEquals(MotoTripAutoStartPolicy.Event.NONE, event)
            }
        }
    }

    @Test
    fun rejectsImplausibleGpsSpeed() {
        val policy = MotoTripAutoStartPolicy()
        assertEquals(
            MotoTripAutoStartPolicy.Event.NONE,
            policy.observe(400f, 5f, 0.5f, 1_000_000_000L)
        )
        assertEquals(
            MotoTripAutoStartPolicy.Event.NONE,
            policy.observe(18f, 5f, 0.5f, 2_000_000_000L)
        )
    }

    @Test
    fun rejectsUnreliableSpeedAccuracy() {
        val policy = MotoTripAutoStartPolicy()
        assertEquals(
            MotoTripAutoStartPolicy.Event.NONE,
            policy.observe(20f, 5f, 5f, 1_000_000_000L)
        )
    }

    @Test
    fun acceptsExactMovementAndAccuracyBoundaries() {
        val policy = MotoTripAutoStartPolicy()
        for (second in 1L..4L) {
            assertEquals(
                MotoTripAutoStartPolicy.Event.NONE,
                policy.observe(8f, 20f, 2.5f, second * 1_000_000_000L)
            )
        }
        assertEquals(
            MotoTripAutoStartPolicy.Event.START,
            policy.observe(8f, 20f, 2.5f, 5_000_000_000L)
        )
    }

    @Test
    fun rejectsValuesJustBeyondMovementAndAccuracyBoundaries() {
        val policy = MotoTripAutoStartPolicy()
        assertEquals(
            MotoTripAutoStartPolicy.Event.NONE,
            policy.observe(8f, 20.01f, 2.5f, 1_000_000_000L)
        )
        assertEquals(
            MotoTripAutoStartPolicy.Event.NONE,
            policy.observe(8f, 20f, 2.51f, 2_000_000_000L)
        )
        assertEquals(
            MotoTripAutoStartPolicy.Event.NONE,
            policy.observe(7.99f, 20f, 2.5f, 3_000_000_000L)
        )
    }

    @Test
    fun acceptsExactMaximumFixGapAndRestartsAfterOneMillisecondBeyondIt() {
        val exactGapPolicy = MotoTripAutoStartPolicy()
        for (elapsedMillis in listOf(1_000L, 3_500L, 6_000L, 8_500L)) {
            assertEquals(
                MotoTripAutoStartPolicy.Event.NONE,
                exactGapPolicy.observe(18f, 5f, 0.5f, elapsedMillis * 1_000_000L)
            )
        }
        assertEquals(
            MotoTripAutoStartPolicy.Event.START,
            exactGapPolicy.observe(18f, 5f, 0.5f, 11_000_000_000L)
        )

        val excessiveGapPolicy = MotoTripAutoStartPolicy()
        assertEquals(
            MotoTripAutoStartPolicy.Event.NONE,
            excessiveGapPolicy.observe(18f, 5f, 0.5f, 1_000_000_000L)
        )
        for (elapsedMillis in listOf(3_501L, 6_001L, 8_501L, 11_001L)) {
            assertEquals(
                MotoTripAutoStartPolicy.Event.NONE,
                excessiveGapPolicy.observe(18f, 5f, 0.5f, elapsedMillis * 1_000_000L)
            )
        }
        assertEquals(
            MotoTripAutoStartPolicy.Event.START,
            excessiveGapPolicy.observe(18f, 5f, 0.5f, 13_501_000_000L)
        )
    }

    @Test
    fun acceptsMaximumPlausibleSpeedAndRejectsAnythingHigher() {
        val maximumSpeedPolicy = MotoTripAutoStartPolicy()
        for (second in 1L..4L) {
            assertEquals(
                MotoTripAutoStartPolicy.Event.NONE,
                maximumSpeedPolicy.observe(360f, 5f, 0.5f, second * 1_000_000_000L)
            )
        }
        assertEquals(
            MotoTripAutoStartPolicy.Event.START,
            maximumSpeedPolicy.observe(360f, 5f, 0.5f, 5_000_000_000L)
        )

        val excessiveSpeedPolicy = MotoTripAutoStartPolicy()
        assertEquals(
            MotoTripAutoStartPolicy.Event.NONE,
            excessiveSpeedPolicy.observe(360.01f, 5f, 0.5f, 1_000_000_000L)
        )
        for (second in 2L..5L) {
            assertEquals(
                MotoTripAutoStartPolicy.Event.NONE,
                excessiveSpeedPolicy.observe(18f, 5f, 0.5f, second * 1_000_000_000L)
            )
        }
        assertEquals(
            MotoTripAutoStartPolicy.Event.START,
            excessiveSpeedPolicy.observe(18f, 5f, 0.5f, 6_000_000_000L)
        )
    }

    private fun observe(policy: MotoTripAutoStartPolicy, speedKmh: Float, second: Long) =
        policy.observe(speedKmh, 5f, 0.5f, second * 1_000_000_000L)
}
