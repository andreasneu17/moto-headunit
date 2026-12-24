package com.andrerinas.openheadunit.moto.trip

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.andrerinas.openheadunit.R
import com.andrerinas.openheadunit.App
import com.andrerinas.openheadunit.moto.units.MotoUnitConversion

/**
 * Keeps trip distance/time measurement alive while the Moto dashboard is covered by Android Auto.
 * Started only after an explicit user action while the dashboard is visible.
 */
class MotoTripTrackingService : Service(), LocationListener {

    private var locationManager: LocationManager? = null
    private var updatesRegistered = false
    private var previousAcceptedLocation: Location? = null
    private val fixOrderingPolicy = MotoTripFixOrderingPolicy()
    private var latestStartId: Int = 0
    private val checkpointHandler = Handler(Looper.getMainLooper())
    private val checkpointRunnable = object : Runnable {
        override fun run() {
            if (MotoTripStore.snapshot(this@MotoTripTrackingService).isRunning) {
                // Location permission can be revoked while the foreground service is alive.
                // Do not keep accumulating trip time without the GPS access required for a
                // trustworthy recording; stop cleanly instead of waiting for a process restart.
                if (!hasLocationPermission()) {
                    MotoTripStore.pause(this@MotoTripTrackingService)
                    markGpsUnavailable()
                    checkpointHandler.removeCallbacks(this)
                    stopLocationUpdates()
                    stopForeground(true)
                    stopSelf(latestStartId)
                    return
                }
                MotoTripStore.checkpoint(this@MotoTripTrackingService)
                updateTrackingNotification()
                if (!updatesRegistered) ensureLocationUpdates()
                if (MotoTripStore.snapshot(this@MotoTripTrackingService).isRunning) {
                    checkpointHandler.postDelayed(this, CHECKPOINT_INTERVAL_MS)
                } else {
                    stopLocationUpdates()
                    stopForeground(true)
                    stopSelf(latestStartId)
                }
            } else {
                stopLocationUpdates()
                stopForeground(true)
                stopSelf(latestStartId)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        // A newly created service may receive Android's cached last-known fix immediately.
        // Establish an epoch barrier so only fixes produced after this service instance starts
        // can seed the restored trip's live speed or distance baseline.
        fixOrderingPolicy.reset(android.os.SystemClock.elapsedRealtimeNanos())
        // A persisted speed belongs to the previous service instance. Keep the restored
        // trip running, but hide that reading until this instance receives a fresh GPS fix.
        MotoTripStore.invalidateGpsSpeed(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        val action = intent?.action ?: ACTION_RESTORE
        val wasRunning = MotoTripStore.snapshot(this).isRunning

        when (action) {
            ACTION_PAUSE -> pauseTracking(startId)
            ACTION_RESET -> {
                MotoTripStore.reset(this)
                previousAcceptedLocation = null
                // Ignore GPS callbacks queued before the reset; otherwise an old point can
                // become the new distance anchor and add a pre-reset segment to the fresh trip.
                fixOrderingPolicy.reset(android.os.SystemClock.elapsedRealtimeNanos())
                if (wasRunning && hasLocationPermission()) {
                    // Reset clears the previous live GPS state, but an already-registered
                    // listener will not receive another provider-enabled callback. Re-read the
                    // provider immediately so the dashboard does not remain stuck on "GPS wartet".
                    MotoTripStore.setGpsProviderEnabled(this, isGpsProviderEnabled())
                    startTrackingNotification()
                    ensureLocationUpdates()
                    updateTrackingNotification()
                    startCheckpoints()
                } else {
                    if (wasRunning) MotoTripStore.pause(this)
                    checkpointHandler.removeCallbacks(checkpointRunnable)
                    stopLocationUpdates()
                    stopForeground(true)
                    stopSelf(startId)
                }
            }
            ACTION_START -> {
                if (hasLocationPermission()) {
                    startTrackingNotification()
                    startTracking()
                } else {
                    // Do not leave the persisted trip timer running after location access
                    // has been revoked while the service is being started again.
                    MotoTripStore.pause(this)
                    markGpsUnavailable()
                    stopForeground(true)
                    stopSelf(startId)
                }
            }
            ACTION_RESTORE -> {
                if (MotoTripStore.snapshot(this).isRunning) {
                    if (hasLocationPermission()) {
                        startTrackingNotification()
                        ensureLocationUpdates()
                        updateTrackingNotification()
                        startCheckpoints()
                    } else {
                        MotoTripStore.pause(this)
                        markGpsUnavailable()
                        stopForeground(true)
                        stopSelf(startId)
                    }
                } else {
                    stopForeground(true)
                    stopSelf(startId)
                }
            }
        }
        return START_STICKY
    }

    override fun onLocationChanged(location: Location) {
        if (!MotoTripStore.snapshot(this).isRunning) return
        // Advance callback ordering before checking quality. A newer but unusable fix must
        // invalidate the distance baseline, yet an older callback arriving afterwards must
        // not be allowed to clear or replace that newer state.
        val nowElapsedRealtimeNanos = android.os.SystemClock.elapsedRealtimeNanos()
        if (!fixOrderingPolicy.accept(
                location.elapsedRealtimeNanos,
                nowElapsedRealtimeNanos
            )
        ) {
            // A delayed or duplicate callback must not invalidate speed from a newer fix.
            return
        }

        val accuracyMeters = if (location.hasAccuracy()) location.accuracy else Float.NaN
        if (!MotoTripLocationPolicy.isUsableFix(
                accuracyMeters = accuracyMeters,
                fixElapsedRealtimeNanos = location.elapsedRealtimeNanos,
                nowElapsedRealtimeNanos = nowElapsedRealtimeNanos,
                latitude = location.latitude,
                longitude = location.longitude
            )
        ) {
            // Do not connect a later point to a stale or malformed fix across a GPS outage.
            previousAcceptedLocation = null
            MotoTripStore.invalidateGpsSpeed(this)
            return
        }

        // Preserve the accepted fix but normalize its tolerated future timestamp before it
        // becomes a distance anchor. Otherwise the next genuine fix can appear out of order.
        val acceptedLocation = if (location.elapsedRealtimeNanos > nowElapsedRealtimeNanos) {
            Location(location).apply {
                setElapsedRealtimeNanos(nowElapsedRealtimeNanos)
            }
        } else {
            location
        }
        val previous = previousAcceptedLocation
        MotoTripStore.recordLocation(this, acceptedLocation, previous)

        if (previous == null) {
            previousAcceptedLocation = Location(acceptedLocation)
        } else {
            val previousFix = previous.toTripFix()
            val currentFix = acceptedLocation.toTripFix()
            val isNoiseOnly = MotoTripDistancePolicy.isNoiseOnlyRejection(previousFix, currentFix)
            // Keep the anchor through small, otherwise-valid movements. Once their cumulative
            // displacement clears the noise threshold, the full segment is counted. Invalid
            // gaps/jumps still advance the anchor so they cannot be bridged later.
            if (!isNoiseOnly) previousAcceptedLocation = Location(acceptedLocation)
        }
    }

    @Suppress("DEPRECATION")
    override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) = Unit

    override fun onProviderEnabled(provider: String) {
        if (provider != LocationManager.GPS_PROVIDER) return
        previousAcceptedLocation = null
        // Discard any queued fix from before the provider became available.
        fixOrderingPolicy.reset(android.os.SystemClock.elapsedRealtimeNanos())
        MotoTripStore.invalidateGpsSpeed(this)
        // Provider callbacks may already be queued when pause removes location updates.
        // Do not let a late callback resurrect the active GPS indicator for an idle trip.
        if (!MotoTripStore.snapshot(this).isRunning) {
            markGpsUnavailable()
            return
        }
        MotoTripStore.setGpsProviderEnabled(this, true)
        updateTrackingNotification()
    }

    override fun onProviderDisabled(provider: String) {
        if (provider != LocationManager.GPS_PROVIDER) return
        previousAcceptedLocation = null
        // A provider transition starts a new fix epoch; queued callbacks from the old state
        // must not restore a stale speed or become the next distance anchor.
        fixOrderingPolicy.reset(android.os.SystemClock.elapsedRealtimeNanos())
        // A provider transition invalidates the last fix immediately; do not show a stale
        // speed while the dashboard waits for the GPS receiver to produce a fresh sample.
        MotoTripStore.invalidateGpsSpeed(this)
        MotoTripStore.setGpsProviderEnabled(this, false)
        if (MotoTripStore.snapshot(this).isRunning) updateTrackingNotification()
    }

    override fun onDestroy() {
        checkpointHandler.removeCallbacksAndMessages(null)
        stopLocationUpdates()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun Location.toTripFix() = MotoTripDistancePolicy.Fix(
        latitude = latitude,
        longitude = longitude,
        accuracyMeters = if (hasAccuracy()) accuracy else Float.MAX_VALUE,
        elapsedRealtimeNanos = elapsedRealtimeNanos
    )

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun startTracking() {
        if (!hasLocationPermission()) {
            MotoTripStore.pause(this)
            stopForeground(true)
            stopSelf(latestStartId)
            return
        }
        MotoTripStore.start(this)
        previousAcceptedLocation = null
        // A newly started trip must not inherit callbacks queued while recording was idle.
        fixOrderingPolicy.reset(android.os.SystemClock.elapsedRealtimeNanos())
        ensureLocationUpdates()
        updateTrackingNotification()
        startCheckpoints()
    }

    private fun pauseTracking(startId: Int) {
        MotoTripStore.pause(this)
        checkpointHandler.removeCallbacks(checkpointRunnable)
        previousAcceptedLocation = null
        fixOrderingPolicy.reset()
        stopLocationUpdates()
        markGpsUnavailable()
        stopForeground(true)
        // Stop only this start request: a newer ACTION_START may already have arrived.
        stopSelf(startId)
    }

    @SuppressLint("MissingPermission")
    private fun ensureLocationUpdates() {
        if (updatesRegistered) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            MotoTripStore.pause(this)
            markGpsUnavailable()
            stopForeground(true)
            stopSelf(latestStartId)
            return
        }

        val manager = getSystemService(LOCATION_SERVICE) as? LocationManager ?: run {
            MotoTripStore.pause(this)
            markGpsUnavailable()
            stopForeground(true)
            stopSelf(latestStartId)
            return
        }
        locationManager = manager

        try {
            // Register even while GPS is switched off. Android will notify this listener when
            // the provider is enabled again, allowing the service to recover without a restart.
            val providerEnabled = try {
                manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
            } catch (_: Exception) {
                false
            }
            MotoTripStore.setGpsProviderEnabled(this, providerEnabled)
            manager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                LOCATION_INTERVAL_MS,
                0f,
                this,
                Looper.getMainLooper()
            )
            updatesRegistered = true
        } catch (_: SecurityException) {
            MotoTripStore.pause(this)
            markGpsUnavailable()
            stopForeground(true)
            stopSelf(latestStartId)
        } catch (_: IllegalArgumentException) {
            // The provider may have disappeared or become invalid between the availability
            // check and registration. Do not leave a stale "GPS enabled" state or speed
            // visible; the checkpoint loop will retry registration on its next pass.
            previousAcceptedLocation = null
            // Registration failure starts a new GPS epoch too: callbacks queued by a
            // previous registration must not revive the old distance or speed state.
            fixOrderingPolicy.reset(android.os.SystemClock.elapsedRealtimeNanos())
            MotoTripStore.invalidateGpsSpeed(this)
            MotoTripStore.setGpsProviderEnabled(this, false)
        }
    }

    private fun isGpsProviderEnabled(): Boolean = try {
        (getSystemService(LOCATION_SERVICE) as? LocationManager)
            ?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true
    } catch (_: Exception) {
        false
    }

    private fun markGpsUnavailable() {
        previousAcceptedLocation = null
        MotoTripStore.invalidateGpsSpeed(this)
        MotoTripStore.setGpsProviderEnabled(this, false)
    }

    private fun startCheckpoints() {
        checkpointHandler.removeCallbacks(checkpointRunnable)
        checkpointHandler.postDelayed(checkpointRunnable, CHECKPOINT_INTERVAL_MS)
    }

    private fun stopLocationUpdates() {
        if (!updatesRegistered) return
        try {
            locationManager?.removeUpdates(this)
        } catch (_: SecurityException) {
            // Permission may have been revoked in Android Settings.
        } catch (_: IllegalArgumentException) {
            // The provider/listener registration may already have been invalidated by Android.
        }
        updatesRegistered = false
    }

    private fun startTrackingNotification() {
        val notification = buildTrackingNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    /** Refresh the persistent notification with the latest persisted trip counters. */
    private fun updateTrackingNotification() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildTrackingNotification())
    }

    private fun buildTrackingNotification(): android.app.Notification {
        val snapshot = MotoTripStore.snapshot(this)
        val settings = App.provide(this).settings
        val distance = MotoUnitConversion.distanceFromMeters(
            snapshot.distanceMeters,
            settings.motoDistanceUnit
        )
        val distanceLabel = MotoUnitConversion.distanceLabel(settings.motoDistanceUnit)
        val totalSeconds = (snapshot.elapsedMillis / 1_000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val speedText = when {
            !snapshot.gpsProviderEnabled -> "GPS aus"
            snapshot.speedKmh != null -> String.format(
                java.util.Locale.getDefault(),
                "%.0f %s",
                MotoUnitConversion.speedFromKmh(snapshot.speedKmh, settings.motoSpeedUnit),
                MotoUnitConversion.speedLabel(settings.motoSpeedUnit)
            )
            else -> "GPS wartet"
        }
        val content = String.format(
            java.util.Locale.getDefault(),
            "%.1f %s · %02d:%02d · %s",
            distance,
            distanceLabel,
            hours,
            minutes,
            speedText
        )
        val dashboardIntent = Intent(
            this,
            com.andrerinas.openheadunit.moto.dashboard.MotoDashboardActivity::class.java
        ).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val dashboardPendingIntent = PendingIntent.getActivity(
            this,
            DASHBOARD_PENDING_INTENT_REQUEST,
            dashboardIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val pauseIntent = Intent(this, MotoTripTrackingService::class.java).apply {
            action = ACTION_PAUSE
        }
        val pausePendingIntent = PendingIntent.getService(
            this,
            PAUSE_PENDING_INTENT_REQUEST,
            pauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_moto_trip_notification)
            .setContentTitle("Moto headUnit · Fahrtaufzeichnung")
            .setContentText(content)
            .setContentIntent(dashboardPendingIntent)
            .addAction(
                android.R.drawable.ic_media_pause,
                "Pausieren",
                pausePendingIntent
            )
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Moto-Fahrtaufzeichnung",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Zeigt an, wenn der GPS-Fahrtzähler aktiv ist."
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val ACTION_START = "com.andrerinas.openheadunit.moto.trip.START"
        const val ACTION_PAUSE = "com.andrerinas.openheadunit.moto.trip.PAUSE"
        const val ACTION_RESET = "com.andrerinas.openheadunit.moto.trip.RESET"
        const val ACTION_RESTORE = "com.andrerinas.openheadunit.moto.trip.RESTORE"
        private const val CHANNEL_ID = "moto_trip_tracking"
        private const val NOTIFICATION_ID = 7104
        private const val PAUSE_PENDING_INTENT_REQUEST = 7105
        private const val DASHBOARD_PENDING_INTENT_REQUEST = 7106
        private const val LOCATION_INTERVAL_MS = 2_000L
        private const val CHECKPOINT_INTERVAL_MS = 5_000L
    }
}
