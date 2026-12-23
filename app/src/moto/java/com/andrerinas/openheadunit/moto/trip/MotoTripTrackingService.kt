package com.andrerinas.openheadunit.moto.trip

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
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

/**
 * Keeps trip distance/time measurement alive while the Moto dashboard is covered by Android Auto.
 * Started only after an explicit user action while the dashboard is visible.
 */
class MotoTripTrackingService : Service(), LocationListener {

    private var locationManager: LocationManager? = null
    private var updatesRegistered = false
    private var previousAcceptedLocation: Location? = null
    private val checkpointHandler = Handler(Looper.getMainLooper())
    private val checkpointRunnable = object : Runnable {
        override fun run() {
            if (MotoTripStore.snapshot(this@MotoTripTrackingService).isRunning) {
                MotoTripStore.checkpoint(this@MotoTripTrackingService)
                if (!updatesRegistered) ensureLocationUpdates()
                if (MotoTripStore.snapshot(this@MotoTripTrackingService).isRunning) {
                    checkpointHandler.postDelayed(this, CHECKPOINT_INTERVAL_MS)
                } else {
                    stopLocationUpdates()
                    stopForeground(true)
                    stopSelf()
                }
            } else {
                stopLocationUpdates()
                stopForeground(true)
                stopSelf()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_RESTORE
        val wasRunning = MotoTripStore.snapshot(this).isRunning

        when (action) {
            ACTION_PAUSE -> pauseTracking()
            ACTION_RESET -> {
                MotoTripStore.reset(this)
                previousAcceptedLocation = null
                if (wasRunning && hasLocationPermission()) {
                    if (startTrackingNotification()) {
                        ensureLocationUpdates()
                        startCheckpoints()
                    }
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
                    if (startTrackingNotification()) startTracking()
                } else {
                    // Permission can be revoked between the dashboard check and service start.
                    // Never leave persisted state marked running without an active location service.
                    MotoTripStore.pause(this)
                    checkpointHandler.removeCallbacks(checkpointRunnable)
                    previousAcceptedLocation = null
                    stopLocationUpdates()
                    stopForeground(true)
                    stopSelf(startId)
                }
            }
            ACTION_RESTORE -> {
                if (MotoTripStore.snapshot(this).isRunning && hasLocationPermission()) {
                    if (startTrackingNotification()) {
                        ensureLocationUpdates()
                        startCheckpoints()
                    }
                } else {
                    MotoTripStore.pause(this)
                    stopForeground(true)
                    stopSelf(startId)
                }
            }
        }
        return START_STICKY
    }

    override fun onLocationChanged(location: Location) {
        if (!MotoTripStore.snapshot(this).isRunning) return
        val nowElapsedRealtimeNanos = android.os.SystemClock.elapsedRealtimeNanos()
        val accuracyMeters = if (location.hasAccuracy()) location.accuracy else Float.NaN
        if (!MotoTripLocationPolicy.isUsableFix(
                accuracyMeters = accuracyMeters,
                fixElapsedRealtimeNanos = location.elapsedRealtimeNanos,
                nowElapsedRealtimeNanos = nowElapsedRealtimeNanos,
                latitude = location.latitude,
                longitude = location.longitude
            )
        ) {
            // Do not connect a later point to a stale or malformed fix across a GPS outage,
            // and do not keep presenting the previous speed as if it were still current.
            previousAcceptedLocation = null
            MotoTripStore.clearSpeed(this)
            return
        }

        MotoTripStore.recordLocation(this, location, previousAcceptedLocation)
        previousAcceptedLocation = Location(location)
    }

    @Suppress("DEPRECATION")
    override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) = Unit

    override fun onProviderEnabled(provider: String) {
        if (provider != LocationManager.GPS_PROVIDER) return
        previousAcceptedLocation = null
        MotoTripStore.setGpsProviderEnabled(this, true)
    }

    override fun onProviderDisabled(provider: String) {
        if (provider != LocationManager.GPS_PROVIDER) return
        previousAcceptedLocation = null
        MotoTripStore.setGpsProviderEnabled(this, false)
    }

    override fun onDestroy() {
        checkpointHandler.removeCallbacksAndMessages(null)
        stopLocationUpdates()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun startTracking() {
        if (!hasLocationPermission()) {
            // Permission may be revoked after ACTION_START's first check but before this method.
            // Reconcile the persisted timer here as well; otherwise it can remain falsely running.
            stopTrackingAfterLocationFailure()
            return
        }
        MotoTripStore.start(this)
        previousAcceptedLocation = null
        ensureLocationUpdates()
        startCheckpoints()
    }

    private fun pauseTracking() {
        MotoTripStore.pause(this)
        checkpointHandler.removeCallbacks(checkpointRunnable)
        previousAcceptedLocation = null
        stopLocationUpdates()
        stopForeground(true)
        stopSelf()
    }

    @SuppressLint("MissingPermission")
    private fun ensureLocationUpdates() {
        if (updatesRegistered) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            stopTrackingAfterLocationFailure()
            return
        }

        val manager = getSystemService(LOCATION_SERVICE) as? LocationManager ?: run {
            stopTrackingAfterLocationFailure()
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
            stopTrackingAfterLocationFailure()
        } catch (_: IllegalArgumentException) {
            // A provider that rejects registration cannot produce trip fixes. Do not keep
            // the elapsed timer running as though GPS tracking were active.
            stopTrackingAfterLocationFailure()
        }
    }

    private fun stopTrackingAfterLocationFailure() {
        MotoTripStore.pause(this)
        previousAcceptedLocation = null
        checkpointHandler.removeCallbacks(checkpointRunnable)
        stopLocationUpdates()
        stopForeground(true)
        stopSelf()
    }

    private fun startCheckpoints() {
        // Only checkpoint while a location listener is actually registered. This also prevents
        // a failed start/restore from leaving a timer-only service alive.
        if (!updatesRegistered || !MotoTripStore.snapshot(this).isRunning) return
        checkpointHandler.removeCallbacks(checkpointRunnable)
        checkpointHandler.postDelayed(checkpointRunnable, CHECKPOINT_INTERVAL_MS)
    }

    private fun stopLocationUpdates() {
        if (!updatesRegistered) return
        try {
            locationManager?.removeUpdates(this)
        } catch (_: SecurityException) {
            // Permission may have been revoked in Android Settings.
        }
        updatesRegistered = false
    }

    private fun startTrackingNotification(): Boolean {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_moto_trip_notification)
            .setContentTitle("Moto headUnit · Fahrtaufzeichnung")
            .setContentText("GPS-Fahrtmessung läuft")
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (_: SecurityException) {
            // Location permission or the location foreground-service grant may be revoked
            // between the caller's check and startForeground().
            stopTrackingAfterLocationFailure()
            false
        } catch (_: IllegalStateException) {
            // Android 12+ can reject a foreground-service promotion after its start window.
            stopTrackingAfterLocationFailure()
            false
        }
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
        private const val LOCATION_INTERVAL_MS = 2_000L
        private const val CHECKPOINT_INTERVAL_MS = 5_000L
    }
}
