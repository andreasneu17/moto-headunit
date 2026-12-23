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
            tripElapsedMillis = saturatingAdd(tripBaseMillis, interval),
            totalElapsedMillis = saturatingAdd(totalBaseMillis, interval)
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
            tripBaseMillis = saturatingAdd(tripBaseMillis, interval),
            totalBaseMillis = saturatingAdd(totalBaseMillis, interval),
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
            totalBaseMillis = saturatingAdd(totalBaseMillis, interval),
            startedElapsedMillis = if (wasRunning) nowElapsedMillis.coerceAtLeast(0L) else 0L
        )
    }

    fun checkpoint(
        tripBaseMillis: Long,
        totalBaseMillis: Long,
        startedElapsedMillis: Long,
        nowElapsedMillis: Long
    ): Bases {
        if (startedElapsedMillis < 0L || nowElapsedMillis < 0L ||
            nowElapsedMillis < startedElapsedMillis
        ) {
            return Bases(
                nonNegative(tripBaseMillis),
                nonNegative(totalBaseMillis),
                startedElapsedMillis
            )
        }
        val interval = nowElapsedMillis - startedElapsedMillis
        return Bases(
            tripBaseMillis = saturatingAdd(tripBaseMillis, interval),
            totalBaseMillis = saturatingAdd(totalBaseMillis, interval),
            startedElapsedMillis = nowElapsedMillis
        )
    }

    private fun saturatingAdd(base: Long, increment: Long): Long {
        val safeBase = nonNegative(base)
        val safeIncrement = nonNegative(increment)
        return if (Long.MAX_VALUE - safeBase < safeIncrement) Long.MAX_VALUE
        else safeBase + safeIncrement
    }

    private fun elapsedInterval(started: Long, now: Long, isRunning: Boolean): Long =
        if (isRunning && started >= 0L && now >= started) now - started else 0L

    private fun nonNegative(value: Long) = value.coerceAtLeast(0L)
}
