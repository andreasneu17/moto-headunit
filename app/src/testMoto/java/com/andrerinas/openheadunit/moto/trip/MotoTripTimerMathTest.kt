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
    fun pauseDoesNotAddElapsedTimeForFutureStartMarker() {
        val bases = MotoTripTimerMath.pause(
            tripBaseMillis = 5_000L,
            totalBaseMillis = 125_000L,
            startedElapsedMillis = 40_000L,
            nowElapsedMillis = 32_000L
        )
        assertEquals(5_000L, bases.tripBaseMillis)
        assertEquals(125_000L, bases.totalBaseMillis)
        assertEquals(0L, bases.startedElapsedMillis)
    }

    @Test
    fun resetDoesNotAddElapsedTimeForFutureStartMarker() {
        val bases = MotoTripTimerMath.reset(
            totalBaseMillis = 125_000L,
            startedElapsedMillis = 40_000L,
            nowElapsedMillis = 32_000L,
            wasRunning = true
        )
        assertEquals(0L, bases.tripBaseMillis)
        assertEquals(125_000L, bases.totalBaseMillis)
        assertEquals(32_000L, bases.startedElapsedMillis)
    }

    @Test
    fun checkpointWithNegativeNowKeepsStartMarkerForLaterRecovery() {
        val bases = MotoTripTimerMath.checkpoint(
            tripBaseMillis = 5_000L,
            totalBaseMillis = 125_000L,
            startedElapsedMillis = 20_000L,
            nowElapsedMillis = -1L
        )
        assertEquals(5_000L, bases.tripBaseMillis)
        assertEquals(125_000L, bases.totalBaseMillis)
        assertEquals(20_000L, bases.startedElapsedMillis)
    }

    @Test
    fun checkpointReanchorsFutureStartWithoutAddingElapsedTime() {
        val bases = MotoTripTimerMath.checkpoint(
            tripBaseMillis = 5_000L,
            totalBaseMillis = 125_000L,
            startedElapsedMillis = 40_000L,
            nowElapsedMillis = 32_000L
        )
        assertEquals(5_000L, bases.tripBaseMillis)
        assertEquals(125_000L, bases.totalBaseMillis)
        assertEquals(32_000L, bases.startedElapsedMillis)
    }

    @Test
    fun snapshotRejectsNegativeStartAndCheckpointReanchorsIt() {
        val snapshot = MotoTripTimerMath.snapshot(
            tripBaseMillis = 5_000L,
            totalBaseMillis = 125_000L,
            startedElapsedMillis = Long.MIN_VALUE,
            nowElapsedMillis = 32_000L,
            isRunning = true
        )
        assertEquals(5_000L, snapshot.tripElapsedMillis)
        assertEquals(125_000L, snapshot.totalElapsedMillis)

        val bases = MotoTripTimerMath.checkpoint(
            tripBaseMillis = 5_000L,
            totalBaseMillis = 125_000L,
            startedElapsedMillis = Long.MIN_VALUE,
            nowElapsedMillis = 32_000L
        )
        assertEquals(5_000L, bases.tripBaseMillis)
        assertEquals(125_000L, bases.totalBaseMillis)
        assertEquals(32_000L, bases.startedElapsedMillis)
    }

    @Test
    fun snapshotSaturatesInsteadOfWrappingLongRunningCounters() {
        val snapshot = MotoTripTimerMath.snapshot(
            tripBaseMillis = Long.MAX_VALUE - 500L,
            totalBaseMillis = Long.MAX_VALUE - 500L,
            startedElapsedMillis = 1_000L,
            nowElapsedMillis = 2_000L,
            isRunning = true
        )
        assertEquals(Long.MAX_VALUE, snapshot.tripElapsedMillis)
        assertEquals(Long.MAX_VALUE, snapshot.totalElapsedMillis)
    }

    @Test
    fun checkpointSaturatesInsteadOfWrappingPersistedCounters() {
        val bases = MotoTripTimerMath.checkpoint(
            tripBaseMillis = Long.MAX_VALUE - 100L,
            totalBaseMillis = Long.MAX_VALUE - 100L,
            startedElapsedMillis = 10L,
            nowElapsedMillis = 1_000L
        )
        assertEquals(Long.MAX_VALUE, bases.tripBaseMillis)
        assertEquals(Long.MAX_VALUE, bases.totalBaseMillis)
        assertEquals(1_000L, bases.startedElapsedMillis)
    }
    @Test
    fun checkpointedTimerContinuesFromPersistedBaseAfterServiceRecreation() {
        // The service checkpoints to preferences before process death. A restarted service
        // reads these values and resumes the live interval from the checkpoint timestamp.
        val persisted = MotoTripTimerMath.checkpoint(
            tripBaseMillis = 18_000L,
            totalBaseMillis = 3_618_000L,
            startedElapsedMillis = 100_000L,
            nowElapsedMillis = 125_000L
        )
        val restoredSnapshot = MotoTripTimerMath.snapshot(
            tripBaseMillis = persisted.tripBaseMillis,
            totalBaseMillis = persisted.totalBaseMillis,
            startedElapsedMillis = persisted.startedElapsedMillis,
            nowElapsedMillis = 132_000L,
            isRunning = true
        )
        assertEquals(50_000L, restoredSnapshot.tripElapsedMillis)
        assertEquals(3_650_000L, restoredSnapshot.totalElapsedMillis)
    }

    @Test
    fun rebootRecoveryDoesNotCountTimeAcrossDifferentMonotonicClockEpochs() {
        // After reboot the store marks the interrupted trip paused; elapsedRealtime from
        // the previous boot must never be subtracted from the new boot's smaller clock.
        val restoredSnapshot = MotoTripTimerMath.snapshot(
            tripBaseMillis = 18_000L,
            totalBaseMillis = 3_618_000L,
            startedElapsedMillis = 100_000L,
            nowElapsedMillis = 7_000L,
            isRunning = false
        )
        assertEquals(18_000L, restoredSnapshot.tripElapsedMillis)
        assertEquals(3_618_000L, restoredSnapshot.totalElapsedMillis)
    }

}
