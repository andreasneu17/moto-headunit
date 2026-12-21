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
    private const val KEY_ELAPSED_BASE_MS = "elapsed_base_ms"
    private const val KEY_RUNNING = "running"
    private const val KEY_STARTED_ELAPSED_MS = "started_elapsed_ms"
    private const val KEY_BOOT_COUNT = "boot_count"
    private const val KEY_BOOT_EPOCH_MS = "boot_epoch_ms"
    private const val KEY_SPEED_KMH = "speed_kmh"
    private const val KEY_SPEED_UPDATED_ELAPSED_MS = "speed_updated_elapsed_ms"
    private const val KEY_SERVICE_HEARTBEAT_ELAPSED_MS = "service_heartbeat_elapsed_ms"

    data class Snapshot(
        val distanceMeters: Double,
        val elapsedMillis: Long,
        val isRunning: Boolean,
        val speedKmh: Int?
    )

    @Synchronized
    fun snapshot(context: Context): Snapshot {
        val prefs = preferences(context)
        var running = prefs.getBoolean(KEY_RUNNING, false)
        val now = SystemClock.elapsedRealtime()
        if (running && !sameBoot(prefs, context)) {
            prefs.edit()
                .putBoolean(KEY_RUNNING, false)
                .putLong(KEY_STARTED_ELAPSED_MS, 0L)
                .apply()
            running = false
        }

        var base = prefs.getLong(KEY_ELAPSED_BASE_MS, 0L).coerceAtLeast(0L)
        val started = prefs.getLong(KEY_STARTED_ELAPSED_MS, now)
        val heartbeat = prefs.getLong(KEY_SERVICE_HEARTBEAT_ELAPSED_MS, started)
        if (running && (heartbeat <= 0L || now < heartbeat || now - heartbeat > SERVICE_STALE_AFTER_MS)) {
            // The FGS heartbeat stopped. Freeze time at its last checkpoint instead of pretending
            // the ride continued while no GPS service was recording it.
            val frozen = if (heartbeat >= started && started > 0L) {
                base + heartbeat - started
            } else {
                base
            }.coerceAtLeast(base)
            prefs.edit()
                .putBoolean(KEY_RUNNING, false)
                .putLong(KEY_ELAPSED_BASE_MS, frozen)
                .putLong(KEY_STARTED_ELAPSED_MS, 0L)
                .apply()
            base = frozen
            running = false
        }
        val elapsed = if (running && now >= started) base + (now - started) else base
        val speedTime = prefs.getLong(KEY_SPEED_UPDATED_ELAPSED_MS, 0L)
        val speed = if (speedTime > 0L && now >= speedTime && now - speedTime <= SPEED_STALE_AFTER_MS) {
            prefs.getInt(KEY_SPEED_KMH, -1).takeIf { it >= 0 }
        } else null

        return Snapshot(
            distanceMeters = prefs.getLong(KEY_DISTANCE_MM, 0L).coerceAtLeast(0L) / 1_000.0,
            elapsedMillis = elapsed,
            isRunning = running,
            speedKmh = speed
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
            .putLong(KEY_SERVICE_HEARTBEAT_ELAPSED_MS, now)
            .apply()
    }

    @Synchronized
    fun pause(context: Context) {
        val prefs = preferences(context)
        if (!prefs.getBoolean(KEY_RUNNING, false)) return
        val now = SystemClock.elapsedRealtime()
        val started = prefs.getLong(KEY_STARTED_ELAPSED_MS, now)
        val base = prefs.getLong(KEY_ELAPSED_BASE_MS, 0L)
        val total = if (sameBoot(prefs, context) && now >= started) base + now - started else base
        prefs.edit()
            .putBoolean(KEY_RUNNING, false)
            .putLong(KEY_ELAPSED_BASE_MS, total.coerceAtLeast(0L))
            .putLong(KEY_STARTED_ELAPSED_MS, 0L)
            .putLong(KEY_SERVICE_HEARTBEAT_ELAPSED_MS, 0L)
            .apply()
    }

    @Synchronized
    fun reset(context: Context) {
        val prefs = preferences(context)
        val wasRunning = prefs.getBoolean(KEY_RUNNING, false) && sameBoot(prefs, context)
        val now = SystemClock.elapsedRealtime()
        prefs.edit()
            .putLong(KEY_DISTANCE_MM, 0L)
            .putLong(KEY_ELAPSED_BASE_MS, 0L)
            .putLong(KEY_STARTED_ELAPSED_MS, if (wasRunning) now else 0L)
            .putLong(KEY_BOOT_COUNT, currentBootCount(context))
            .putLong(KEY_BOOT_EPOCH_MS, currentBootEpoch())
            .putLong(KEY_SERVICE_HEARTBEAT_ELAPSED_MS, if (wasRunning) now else 0L)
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
        prefs.edit()
            .putLong(KEY_ELAPSED_BASE_MS, (base + now - started).coerceAtLeast(0L))
            .putLong(KEY_STARTED_ELAPSED_MS, now)
            .putLong(KEY_SERVICE_HEARTBEAT_ELAPSED_MS, now)
            .apply()
    }

    @Synchronized
    fun recordLocation(context: Context, location: Location, previous: Location?) {
        val prefs = preferences(context)
        val now = SystemClock.elapsedRealtime()
        val speed = if (location.hasSpeed() && location.speed.isFinite() && location.speed >= 0f) {
            (location.speed * 3.6f).roundToLong().toInt().coerceIn(0, 500)
        } else {
            -1
        }

        val editor = prefs.edit()
            .putInt(KEY_SPEED_KMH, speed)
            .putLong(KEY_SPEED_UPDATED_ELAPSED_MS, now)
            .putLong(KEY_SERVICE_HEARTBEAT_ELAPSED_MS, now)

        if (previous != null) {
            val previousFix = previous.toTripFix()
            val currentFix = location.toTripFix()
            val segment = MotoTripDistancePolicy.acceptedSegmentMeters(previousFix, currentFix)
            if (segment != null) {
                val current = prefs.getLong(KEY_DISTANCE_MM, 0L).coerceAtLeast(0L)
                val increment = (segment * 1_000.0).roundToLong()
                editor.putLong(KEY_DISTANCE_MM, (current + increment).coerceAtLeast(current))
            }
        }
        editor.apply()
    }

    private fun Location.toTripFix() = MotoTripDistancePolicy.Fix(
        latitude = latitude,
        longitude = longitude,
        accuracyMeters = if (hasAccuracy()) accuracy else Float.MAX_VALUE,
        elapsedRealtimeNanos = elapsedRealtimeNanos
    )

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun sameBoot(prefs: android.content.SharedPreferences, context: Context): Boolean {
        val storedCount = prefs.getLong(KEY_BOOT_COUNT, -1L)
        val liveCount = currentBootCount(context)
        if (storedCount >= 0L && liveCount >= 0L) return storedCount == liveCount
        val storedEpoch = prefs.getLong(KEY_BOOT_EPOCH_MS, 0L)
        return storedEpoch > 0L && kotlin.math.abs(storedEpoch - currentBootEpoch()) < BOOT_EPOCH_TOLERANCE_MS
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
    private const val SERVICE_STALE_AFTER_MS = 90_000L
    private const val BOOT_EPOCH_TOLERANCE_MS = 120_000L
}
