package com.andrerinas.openheadunit.moto.weather

/** Keeps cached forecasts valid only while their wall-clock age is known and within the TTL. */
internal object MotoWeatherCachePolicy {
    fun isFresh(savedAtMillis: Long, nowMillis: Long, ttlMillis: Long): Boolean {
        if (savedAtMillis <= 0L || nowMillis < savedAtMillis || ttlMillis <= 0L) return false
        return nowMillis - savedAtMillis < ttlMillis
    }

    /** Validates monotonic location timestamps without allowing subtraction overflow. */
    fun isRecentLocationFix(
        fixElapsedNanos: Long,
        nowElapsedNanos: Long,
        maxAgeNanos: Long
    ): Boolean {
        if (fixElapsedNanos <= 0L || nowElapsedNanos <= 0L ||
            maxAgeNanos <= 0L || fixElapsedNanos > nowElapsedNanos
        ) return false
        return nowElapsedNanos - fixElapsedNanos <= maxAgeNanos
    }
}
