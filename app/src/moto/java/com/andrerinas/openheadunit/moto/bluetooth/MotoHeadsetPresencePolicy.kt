package com.andrerinas.openheadunit.moto.bluetooth

/** Validates the cached BLE range state against the monotonic clock and Android boot marker. */
internal object MotoHeadsetPresencePolicy {

    fun isNearby(
        blePresent: Boolean,
        eventElapsedMillis: Long,
        eventBootCount: Long,
        nowElapsedMillis: Long,
        currentBootCount: Long
    ): Boolean {
        if (!blePresent || eventElapsedMillis <= 0L || nowElapsedMillis <= 0L ||
            nowElapsedMillis < eventElapsedMillis
        ) return false
        if (eventBootCount >= 0L && currentBootCount >= 0L &&
            eventBootCount != currentBootCount
        ) return false
        return true
    }
}
