package com.andrerinas.openheadunit.moto.weather

/** Keeps cached forecasts valid only while their wall-clock age is known and within the TTL. */
internal object MotoWeatherCachePolicy {
    fun isFresh(savedAtMillis: Long, nowMillis: Long, ttlMillis: Long): Boolean {
        if (savedAtMillis <= 0L || nowMillis < savedAtMillis || ttlMillis <= 0L) return false
        return nowMillis - savedAtMillis < ttlMillis
    }
}
