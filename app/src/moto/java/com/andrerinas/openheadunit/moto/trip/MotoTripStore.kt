package com.andrerinas.openheadunit.moto.trip

import android.content.Context
import android.location.Location
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import kotlin.math.roundToLong

/**
 * Local persistent state for the Moto trip computer.
 *
 * Elapsed time is measured against elapsedRealtime, not wall-clock time, so changing the clock
 * cannot make a trip suddenly gain or lose minutes. A boot marker detects reboots; a trip that
 * was running through a reboot is safely paused at its last persisted checkpoint.
 */
internal object MotoTripStore {
    private const val PREFS_NAME = "moto_trip_computer"
    private const val KEY_DISTANCE_MM = "distance_mm"
    private const val KEY_TOTAL_DISTANCE_MM = "total_distance_mm"
    private const val KEY_ELAPSED_BASE_MS = "elapsed_base_ms"
    private const val KEY_TOTAL_ELAPSED_BASE_MS = "total_elapsed_base_ms"
    private const val KEY_RUNNING = "running"
    private const val KEY_STARTED_ELAPSED_MS = "started_elapsed_ms"
    private const val KEY_BOOT_COUNT = "boot_count"
    private const val KEY_BOOT_EPOCH_MS = "boot_epoch_ms"
    private const val KEY_SPEED_KMH = "speed_kmh"
    private const val KEY_SPEED_UPDATED_ELAPSED_MS = "speed_updated_elapsed_ms"
    private const val KEY_GPS_PROVIDER_ENABLED = "gps_provider_enabled"

    data class Snapshot(
        val distanceMeters: Double,
        val totalDistanceMeters: Double,
        val elapsedMillis: Long,
        val totalElapsedMillis: Long,
        val isRunning: Boolean,
        val speedKmh: Int?,
        val gpsProviderEnabled: Boolean
    )

    @Synchronized
    fun snapshot(context: Context): Snapshot {
        val prefs = preferences(context)
        var running = prefs.getBoolean(KEY_RUNNING, false)
        val now = SystemClock.elapsedRealtime()
        val hasBootMarker = prefs.getLong(KEY_BOOT_COUNT, -1L) >= 0L ||
            prefs.getLong(KEY_BOOT_EPOCH_MS, 0L) > 0L
        // elapsedRealtime and provider state are both boot-scoped. Clear stale live GPS
        // metadata after every reboot, even when the trip had already been manually paused.
        if (hasBootMarker && !sameBoot(prefs, context)) {
            prefs.edit()
                .putBoolean(KEY_RUNNING, false)
                .putLong(KEY_STARTED_ELAPSED_MS, 0L)
                .putLong(KEY_SPEED_UPDATED_ELAPSED_MS, 0L)
                .putBoolean(KEY_GPS_PROVIDER_ENABLED, false)
                // Rebase the marker so subsequent snapshots do not repeat reboot recovery.
                .putLong(KEY_BOOT_COUNT, currentBootCount(context))
                .putLong(KEY_BOOT_EPOCH_MS, currentBootEpoch())
                .apply()
            running = false
        }

        val base = prefs.getLong(KEY_ELAPSED_BASE_MS, 0L).coerceAtLeast(0L)
        val totalElapsedBase = prefs.getLong(KEY_TOTAL_ELAPSED_BASE_MS, 0L).coerceAtLeast(0L)
        val started = prefs.getLong(KEY_STARTED_ELAPSED_MS, now)
        if (running && (started < 0L || now < started)) {
            // A corrupt or impossible monotonic start timestamp must not leave the timer
            // permanently running while every checkpoint is rejected.
            prefs.edit()
                .putBoolean(KEY_RUNNING, false)
                .putLong(KEY_STARTED_ELAPSED_MS, 0L)
                .apply()
            running = false
        }
        val timers = MotoTripTimerMath.snapshot(
            tripBaseMillis = base,
            totalBaseMillis = totalElapsedBase,
            startedElapsedMillis = started,
            nowElapsedMillis = now,
            isRunning = running
        )
        // GPS cannot be considered active while the trip itself is paused, even if a stale
        // persisted provider flag survived an interrupted service teardown.
        val gpsProviderEnabled = running && prefs.getBoolean(KEY_GPS_PROVIDER_ENABLED, false)
        val speedTime = prefs.getLong(KEY_SPEED_UPDATED_ELAPSED_MS, 0L)
        // A live speed is meaningful only during an active recording with GPS enabled.
        // Fail closed if persisted state is inconsistent (for example after interrupted teardown).
        val speed = if (gpsProviderEnabled && speedTime > 0L &&
            now >= speedTime && now - speedTime <= SPEED_STALE_AFTER_MS
        ) {
            prefs.getInt(KEY_SPEED_KMH, -1).takeIf {
                it in 0..MotoTripSpeedPolicy.MAX_DISPLAYABLE_SPEED_KMH
            }
        } else null

        return Snapshot(
            distanceMeters = prefs.getLong(KEY_DISTANCE_MM, 0L).coerceAtLeast(0L) / 1_000.0,
            totalDistanceMeters = prefs.getLong(KEY_TOTAL_DISTANCE_MM, 0L).coerceAtLeast(0L) / 1_000.0,
            elapsedMillis = timers.tripElapsedMillis,
            totalElapsedMillis = timers.totalElapsedMillis,
            isRunning = running,
            speedKmh = speed,
            gpsProviderEnabled = gpsProviderEnabled
        )
    }

    @Synchronized
    fun start(context: Context) {
        val prefs = preferences(context)
        if (prefs.getBoolean(KEY_RUNNING, false) && sameBoot(prefs, context)) return
        val now = SystemClock.elapsedRealtime()
        prefs.edit()
            .putBoolean(KEY_RUNNING, true)
            .putLong(KEY_STARTED_ELAPSED_MS, now)
            .putLong(KEY_BOOT_COUNT, currentBootCount(context))
            .putLong(KEY_BOOT_EPOCH_MS, currentBootEpoch())
            // A new recording session must never inherit the previous trip's live GPS state.
            .putLong(KEY_SPEED_UPDATED_ELAPSED_MS, 0L)
            .putBoolean(KEY_GPS_PROVIDER_ENABLED, false)
            .apply()
    }

    @Synchronized
    fun pause(context: Context) {
        val prefs = preferences(context)
        if (!prefs.getBoolean(KEY_RUNNING, false)) return
        val now = SystemClock.elapsedRealtime()
        val started = prefs.getLong(KEY_STARTED_ELAPSED_MS, now)
        val base = prefs.getLong(KEY_ELAPSED_BASE_MS, 0L)
        val lifetimeBase = prefs.getLong(KEY_TOTAL_ELAPSED_BASE_MS, 0L).coerceAtLeast(0L)
        val sameBootNow = sameBoot(prefs, context) && now >= started
        val safeNow = if (sameBootNow) now else started
        val timers = MotoTripTimerMath.pause(base, lifetimeBase, started, safeNow)
        prefs.edit()
            .putBoolean(KEY_RUNNING, false)
            .putLong(KEY_ELAPSED_BASE_MS, timers.tripBaseMillis)
            .putLong(KEY_TOTAL_ELAPSED_BASE_MS, timers.totalBaseMillis)
            .putLong(KEY_STARTED_ELAPSED_MS, 0L)
            // Paused trips must not expose a cached live speed or claim the GPS is active.
            .putLong(KEY_SPEED_UPDATED_ELAPSED_MS, 0L)
            .putBoolean(KEY_GPS_PROVIDER_ENABLED, false)
            .apply()
    }

    @Synchronized
    fun reset(context: Context) {
        val prefs = preferences(context)
        val wasRunning = prefs.getBoolean(KEY_RUNNING, false) && sameBoot(prefs, context)
        val now = SystemClock.elapsedRealtime()
        val started = prefs.getLong(KEY_STARTED_ELAPSED_MS, now)
        val lifetimeBase = prefs.getLong(KEY_TOTAL_ELAPSED_BASE_MS, 0L).coerceAtLeast(0L)
        val timers = MotoTripTimerMath.reset(lifetimeBase, started, now, wasRunning)
        prefs.edit()
            .putLong(KEY_DISTANCE_MM, 0L)
            .putLong(KEY_ELAPSED_BASE_MS, timers.tripBaseMillis)
            .putLong(KEY_TOTAL_ELAPSED_BASE_MS, timers.totalBaseMillis)
            .putLong(KEY_STARTED_ELAPSED_MS, timers.startedElapsedMillis)
            .putLong(KEY_BOOT_COUNT, currentBootCount(context))
            .putLong(KEY_BOOT_EPOCH_MS, currentBootEpoch())
            // Reset starts a fresh distance segment; discard the previous live GPS sample.
            .putLong(KEY_SPEED_UPDATED_ELAPSED_MS, 0L)
            .putBoolean(KEY_GPS_PROVIDER_ENABLED, false)
            .putBoolean(KEY_RUNNING, wasRunning)
            .apply()
    }

    @Synchronized
    fun checkpoint(context: Context) {
        val prefs = preferences(context)
        if (!prefs.getBoolean(KEY_RUNNING, false) || !sameBoot(prefs, context)) return
        val now = SystemClock.elapsedRealtime()
        val started = prefs.getLong(KEY_STARTED_ELAPSED_MS, now)
        if (now < started) return
        val base = prefs.getLong(KEY_ELAPSED_BASE_MS, 0L)
        val lifetimeBase = prefs.getLong(KEY_TOTAL_ELAPSED_BASE_MS, 0L).coerceAtLeast(0L)
        val timers = MotoTripTimerMath.checkpoint(base, lifetimeBase, started, now)
        prefs.edit()
            .putLong(KEY_ELAPSED_BASE_MS, timers.tripBaseMillis)
            .putLong(KEY_TOTAL_ELAPSED_BASE_MS, timers.totalBaseMillis)
            .putLong(KEY_STARTED_ELAPSED_MS, timers.startedElapsedMillis)
            .apply()
    }

    @Synchronized
    fun setGpsProviderEnabled(context: Context, enabled: Boolean) {
        val editor = preferences(context).edit()
            .putBoolean(KEY_GPS_PROVIDER_ENABLED, enabled)
        if (!enabled) {
            // A disabled provider invalidates any cached live speed immediately.
            editor.putLong(KEY_SPEED_UPDATED_ELAPSED_MS, 0L)
        }
        editor.apply()
    }

    @Synchronized
    fun invalidateGpsSpeed(context: Context) {
        // A rejected fix must not leave the previous reading visible as if it were current.
        preferences(context).edit()
            .putLong(KEY_SPEED_UPDATED_ELAPSED_MS, 0L)
            .apply()
    }

    @Synchronized
    fun recordLocation(context: Context, location: Location, previous: Location?) {
        val prefs = preferences(context)
        // Keep the persistence boundary authoritative: a delayed callback must never
        // change distance or live speed after the trip was paused or the device rebooted.
        if (!prefs.getBoolean(KEY_RUNNING, false) || !sameBoot(prefs, context)) return

        // Enforce fix quality again at the persistence boundary. The service validates
        // callbacks too, but keeping this guard here prevents future callers or delayed
        // integrations from persisting stale speed or bypassing the distance policy.
        val nowElapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        val accuracyMeters = if (location.hasAccuracy()) location.accuracy else Float.NaN
        if (!MotoTripLocationPolicy.isUsableFix(
                accuracyMeters = accuracyMeters,
                fixElapsedRealtimeNanos = location.elapsedRealtimeNanos,
                nowElapsedRealtimeNanos = nowElapsedRealtimeNanos,
                latitude = location.latitude,
                longitude = location.longitude
            )
        ) {
            // Do not leave a previously accepted speed visible after a newer unusable fix.
            prefs.edit().putLong(KEY_SPEED_UPDATED_ELAPSED_MS, 0L).apply()
            return
        }

        val speedAccuracy = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && location.hasSpeedAccuracy()
        ) location.speedAccuracyMetersPerSecond else null
        val speed = if (location.hasSpeed()) {
            MotoTripSpeedPolicy.displayableSpeedKmh(
                speedMetersPerSecond = location.speed,
                speedAccuracyMetersPerSecond = speedAccuracy
            ) ?: -1
        } else {
            -1
        }

        // Expire the reading from the fix's monotonic timestamp, not callback arrival time.
        // A small future skew is accepted by the location policy; clamp it to now so the
        // just-accepted speed is not hidden until elapsedRealtime catches up with that skew.
        val speedFixElapsedMillis = minOf(
            location.elapsedRealtimeNanos,
            nowElapsedRealtimeNanos
        ) / 1_000_000L
        val editor = prefs.edit()
            .putInt(KEY_SPEED_KMH, speed)
            .putLong(KEY_SPEED_UPDATED_ELAPSED_MS, speedFixElapsedMillis)

        if (previous != null) {
            val previousFix = previous.toTripFix()
            val currentFix = location.toTripFix()
            val segment = MotoTripDistancePolicy.acceptedSegmentMeters(previousFix, currentFix)
            if (segment != null) {
                val increment = (segment * 1_000.0).roundToLong()
                val tripCurrent = prefs.getLong(KEY_DISTANCE_MM, 0L).coerceAtLeast(0L)
                val totalCurrent = prefs.getLong(KEY_TOTAL_DISTANCE_MM, 0L).coerceAtLeast(0L)
                editor
                    .putLong(KEY_DISTANCE_MM, saturatingAdd(tripCurrent, increment))
                    .putLong(KEY_TOTAL_DISTANCE_MM, saturatingAdd(totalCurrent, increment))
            }
        }
        editor.apply()
    }

    /** Prevent a theoretical lifetime-counter overflow from wrapping distance backwards. */
    private fun saturatingAdd(current: Long, increment: Long): Long {
        val safeCurrent = current.coerceAtLeast(0L)
        val safeIncrement = increment.coerceAtLeast(0L)
        return if (Long.MAX_VALUE - safeCurrent < safeIncrement) {
            Long.MAX_VALUE
        } else {
            safeCurrent + safeIncrement
        }
    }

    private fun Location.toTripFix() = MotoTripDistancePolicy.Fix(
        latitude = latitude,
        longitude = longitude,
        accuracyMeters = if (hasAccuracy()) accuracy else Float.MAX_VALUE,
        elapsedRealtimeNanos = elapsedRealtimeNanos
    )

    private fun preferences(context: Context): android.content.SharedPreferences {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        // Migrate existing Moto installs: before lifetime counters existed, the current trip
        // values were the only persisted distance/time totals. Preserve them on first upgrade.
        val editor = prefs.edit()
        var changed = false
        if (!prefs.contains(KEY_TOTAL_DISTANCE_MM)) {
            editor.putLong(
                KEY_TOTAL_DISTANCE_MM,
                prefs.getLong(KEY_DISTANCE_MM, 0L).coerceAtLeast(0L)
            )
            changed = true
        }
        if (!prefs.contains(KEY_TOTAL_ELAPSED_BASE_MS)) {
            editor.putLong(
                KEY_TOTAL_ELAPSED_BASE_MS,
                prefs.getLong(KEY_ELAPSED_BASE_MS, 0L).coerceAtLeast(0L)
            )
            changed = true
        }
        if (changed) editor.apply()
        return prefs
    }

    private fun sameBoot(prefs: android.content.SharedPreferences, context: Context): Boolean {
        val storedCount = prefs.getLong(KEY_BOOT_COUNT, -1L)
        val liveCount = currentBootCount(context)
        if (storedCount >= 0L && liveCount >= 0L) return storedCount == liveCount
        val storedEpoch = prefs.getLong(KEY_BOOT_EPOCH_MS, 0L)
        val currentEpoch = currentBootEpoch()
        if (storedEpoch <= 0L || currentEpoch <= 0L) return false
        // Both values are positive epoch timestamps, so subtract the smaller from the larger.
        // This avoids abs(Long.MIN_VALUE) and signed-overflow edge cases with corrupted prefs.
        val epochDifference = if (storedEpoch >= currentEpoch) {
            storedEpoch - currentEpoch
        } else {
            currentEpoch - storedEpoch
        }
        return epochDifference < BOOT_EPOCH_TOLERANCE_MS
    }

    private fun currentBootCount(context: Context): Long {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return -1L
        return try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1).toLong()
        } catch (_: Exception) {
            -1L
        }
    }

    private fun currentBootEpoch(): Long =
        System.currentTimeMillis() - SystemClock.elapsedRealtime()

    private const val SPEED_STALE_AFTER_MS = 10_000L
    private const val BOOT_EPOCH_TOLERANCE_MS = 120_000L
}
