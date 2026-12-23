package com.andrerinas.openheadunit.moto.trip

import org.junit.Assert.assertEquals
import org.junit.Test

class MotoTripTimerMathTest {

    @Test
    fun snapshotAddsLiveIntervalToBothTripAndLifetime() {
        val snapshot = MotoTripTimerMath.snapshot(
            tripBaseMillis = 5_000L,
            totalBaseMillis = 125_000L,
            startedElapsedMillis = 20_000L,
            nowElapsedMillis = 32_000L,
            isRunning = true
        )
        assertEquals(17_000L, snapshot.tripElapsedMillis)
        assertEquals(137_000L, snapshot.totalElapsedMillis)
    }

    @Test
    fun snapshotCountsTimeWhenTrackingStartsAtElapsedRealtimeZero() {
        val snapshot = MotoTripTimerMath.snapshot(
            tripBaseMillis = 0L,
            totalBaseMillis = 0L,
            startedElapsedMillis = 0L,
            nowElapsedMillis = 5_000L,
            isRunning = true
        )
        assertEquals(5_000L, snapshot.tripElapsedMillis)
        assertEquals(5_000L, snapshot.totalElapsedMillis)
    }

    @Test
    fun pausedSnapshotDoesNotContinueEitherTimer() {
        val snapshot = MotoTripTimerMath.snapshot(
            tripBaseMillis = 5_000L,
            totalBaseMillis = 125_000L,
            startedElapsedMillis = 20_000L,
            nowElapsedMillis = 32_000L,
            isRunning = false
        )
        assertEquals(5_000L, snapshot.tripElapsedMillis)
        assertEquals(125_000L, snapshot.totalElapsedMillis)
    }

    @Test
    fun resetWhileRunningKeepsLifetimeIntervalAndStartsNewTripAtNow() {
        val bases = MotoTripTimerMath.reset(
            totalBaseMillis = 125_000L,
            startedElapsedMillis = 20_000L,
            nowElapsedMillis = 32_000L,
            wasRunning = true
        )
        assertEquals(0L, bases.tripBaseMillis)
        assertEquals(137_000L, bases.totalBaseMillis)
        assertEquals(32_000L, bases.startedElapsedMillis)
    }

    @Test
    fun resetWhilePausedKeepsCumulativeTimeUnchanged() {
        val bases = MotoTripTimerMath.reset(
            totalBaseMillis = 125_000L,
            startedElapsedMillis = 0L,
            nowElapsedMillis = 32_000L,
            wasRunning = false
        )
        assertEquals(0L, bases.tripBaseMillis)
        assertEquals(125_000L, bases.totalBaseMillis)
        assertEquals(0L, bases.startedElapsedMillis)
    }

    @Test
    fun checkpointAccumulatesIntervalAndMovesStartForward() {
        val bases = MotoTripTimerMath.checkpoint(
            tripBaseMillis = 5_000L,
            totalBaseMillis = 125_000L,
            startedElapsedMillis = 20_000L,
            nowElapsedMillis = 32_000L
        )
        assertEquals(17_000L, bases.tripBaseMillis)
        assertEquals(137_000L, bases.totalBaseMillis)
        assertEquals(32_000L, bases.startedElapsedMillis)
    }

    @Test
    fun timerCountersSaturateInsteadOfOverflowing() {
        val snapshot = MotoTripTimerMath.snapshot(
            tripBaseMillis = Long.MAX_VALUE,
            totalBaseMillis = Long.MAX_VALUE - 1L,
            startedElapsedMillis = 10L,
            nowElapsedMillis = 20L,
            isRunning = true
        )
        assertEquals(Long.MAX_VALUE, snapshot.tripElapsedMillis)
        assertEquals(Long.MAX_VALUE, snapshot.totalElapsedMillis)

        val bases = MotoTripTimerMath.checkpoint(
            tripBaseMillis = Long.MAX_VALUE - 1L,
            totalBaseMillis = Long.MAX_VALUE,
            startedElapsedMillis = 10L,
            nowElapsedMillis = 20L
        )
        assertEquals(Long.MAX_VALUE, bases.tripBaseMillis)
        assertEquals(Long.MAX_VALUE, bases.totalBaseMillis)
    }

    @Test
    fun invalidElapsedIntervalDoesNotSubtractCounters() {
        val bases = MotoTripTimerMath.checkpoint(
            tripBaseMillis = 5_000L,
            totalBaseMillis = 125_000L,
            startedElapsedMillis = 40_000L,
            nowElapsedMillis = 32_000L
        )
        assertEquals(5_000L, bases.tripBaseMillis)
        assertEquals(125_000L, bases.totalBaseMillis)
        assertEquals(40_000L, bases.startedElapsedMillis)
    }

    @Test
    fun negativeCorruptStartTimestampCannotOverflowLiveTimerOrCheckpoint() {
        val snapshot = MotoTripTimerMath.snapshot(
            tripBaseMillis = 5_000L,
            totalBaseMillis = 125_000L,
            startedElapsedMillis = Long.MIN_VALUE,
            nowElapsedMillis = 32_000L,
            isRunning = true
        )
        assertEquals(5_000L, snapshot.tripElapsedMillis)
        assertEquals(125_000L, snapshot.totalElapsedMillis)

        val paused = MotoTripTimerMath.pause(
            tripBaseMillis = 5_000L,
            totalBaseMillis = 125_000L,
            startedElapsedMillis = Long.MIN_VALUE,
            nowElapsedMillis = 32_000L
        )
        assertEquals(5_000L, paused.tripBaseMillis)
        assertEquals(125_000L, paused.totalBaseMillis)

        val checkpoint = MotoTripTimerMath.checkpoint(
            tripBaseMillis = 5_000L,
            totalBaseMillis = 125_000L,
            startedElapsedMillis = Long.MIN_VALUE,
            nowElapsedMillis = 32_000L
        )
        assertEquals(5_000L, checkpoint.tripBaseMillis)
        assertEquals(125_000L, checkpoint.totalBaseMillis)
        assertEquals(Long.MIN_VALUE, checkpoint.startedElapsedMillis)
    }
}
