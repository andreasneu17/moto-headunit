package com.andrerinas.openheadunit.moto.weather

/** Keeps cached forecasts valid only while their wall-clock age is known and within the TTL. */
internal object MotoWeatherCachePolicy {
    private const val MIN_FORECAST_EPOCH_SECONDS = 946_684_800L // 2000-01-01 UTC
    private const val MAX_FORECAST_EPOCH_SECONDS = 4_102_444_800L // 2100-01-01 UTC

    /** Keep Unix forecast timestamps within a range supported by the renderer. */
    fun isValidForecastTimestamp(timestampSeconds: Long): Boolean =
        timestampSeconds >= MIN_FORECAST_EPOCH_SECONDS && timestampSeconds < MAX_FORECAST_EPOCH_SECONDS

    fun isFresh(savedAtMillis: Long, nowMillis: Long, ttlMillis: Long): Boolean {
        if (savedAtMillis <= 0L || nowMillis < savedAtMillis || ttlMillis <= 0L) return false
        return nowMillis - savedAtMillis < ttlMillis
    }

    /** Rejects unusable coordinates and fixes whose accuracy is unknown or invalid. */
    fun isUsableLocation(
        latitude: Double,
        longitude: Double,
        hasAccuracy: Boolean,
        accuracyMeters: Float,
        maxAccuracyMeters: Float
    ): Boolean {
        return latitude.isFinite() && latitude in -90.0..90.0 &&
            longitude.isFinite() && longitude in -180.0..180.0 &&
            hasAccuracy && accuracyMeters.isFinite() &&
            accuracyMeters >= 0f && maxAccuracyMeters.isFinite() &&
            maxAccuracyMeters >= 0f && accuracyMeters <= maxAccuracyMeters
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
