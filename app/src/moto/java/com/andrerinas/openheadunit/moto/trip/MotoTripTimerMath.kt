package com.andrerinas.openheadunit.moto.trip

/** Pure elapsed-time accounting for trip and lifetime counters. */
internal object MotoTripTimerMath {

    data class Snapshot(
        val tripElapsedMillis: Long,
        val totalElapsedMillis: Long
    )

    data class Bases(
        val tripBaseMillis: Long,
        val totalBaseMillis: Long,
        val startedElapsedMillis: Long
    )

    fun snapshot(
        tripBaseMillis: Long,
        totalBaseMillis: Long,
        startedElapsedMillis: Long,
        nowElapsedMillis: Long,
        isRunning: Boolean
    ): Snapshot {
        val interval = elapsedInterval(startedElapsedMillis, nowElapsedMillis, isRunning)
        return Snapshot(
            tripElapsedMillis = saturatedAdd(tripBaseMillis, interval),
            totalElapsedMillis = saturatedAdd(totalBaseMillis, interval)
        )
    }

    fun pause(
        tripBaseMillis: Long,
        totalBaseMillis: Long,
        startedElapsedMillis: Long,
        nowElapsedMillis: Long
    ): Bases {
        val interval = elapsedInterval(startedElapsedMillis, nowElapsedMillis, isRunning = true)
        return Bases(
            tripBaseMillis = saturatedAdd(tripBaseMillis, interval),
            totalBaseMillis = saturatedAdd(totalBaseMillis, interval),
            startedElapsedMillis = 0L
        )
    }

    /** Reset the current trip, but fold the running interval into cumulative riding time. */
    fun reset(
        totalBaseMillis: Long,
        startedElapsedMillis: Long,
        nowElapsedMillis: Long,
        wasRunning: Boolean
    ): Bases {
        val interval = elapsedInterval(startedElapsedMillis, nowElapsedMillis, wasRunning)
        return Bases(
            tripBaseMillis = 0L,
            totalBaseMillis = saturatedAdd(totalBaseMillis, interval),
            startedElapsedMillis = if (wasRunning) nowElapsedMillis else 0L
        )
    }

    fun checkpoint(
        tripBaseMillis: Long,
        totalBaseMillis: Long,
        startedElapsedMillis: Long,
        nowElapsedMillis: Long
    ): Bases {
        if (nowElapsedMillis < 0L) {
            return Bases(
                tripBaseMillis.coerceAtLeast(0L),
                totalBaseMillis.coerceAtLeast(0L),
                startedElapsedMillis
            )
        }
        if (startedElapsedMillis < 0L || nowElapsedMillis < startedElapsedMillis) {
            // A corrupted persisted start (negative or ahead of the monotonic clock) must not
            // leave a running trip frozen forever. Re-anchor without inventing elapsed time.
            return Bases(
                tripBaseMillis.coerceAtLeast(0L),
                totalBaseMillis.coerceAtLeast(0L),
                nowElapsedMillis
            )
        }
        val interval = nowElapsedMillis - startedElapsedMillis
        return Bases(
            tripBaseMillis = saturatedAdd(tripBaseMillis, interval),
            totalBaseMillis = saturatedAdd(totalBaseMillis, interval),
            startedElapsedMillis = nowElapsedMillis
        )
    }

    private fun elapsedInterval(started: Long, now: Long, isRunning: Boolean): Long =
        if (isRunning && started >= 0L && now >= started) now - started else 0L

    /** Prevent corrupted or extreme persisted counters from wrapping into negative time. */
    private fun saturatedAdd(base: Long, increment: Long): Long {
        val safeBase = base.coerceAtLeast(0L)
        val safeIncrement = increment.coerceAtLeast(0L)
        return if (Long.MAX_VALUE - safeBase < safeIncrement) Long.MAX_VALUE
        else safeBase + safeIncrement
    }
}
