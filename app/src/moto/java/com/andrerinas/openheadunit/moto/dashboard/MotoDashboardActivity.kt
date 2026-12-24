package com.andrerinas.openheadunit.moto.dashboard

import com.andrerinas.openheadunit.moto.theme.MotoSkinPalette
import com.andrerinas.openheadunit.moto.bluetooth.MotoHeadsetPresencePolicy

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.res.Configuration
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.SystemClock
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.andrerinas.openheadunit.main.MainActivity
import com.andrerinas.openheadunit.App
import com.andrerinas.openheadunit.main.SettingsActivity
import com.andrerinas.openheadunit.moto.trip.MotoTripStore
import com.andrerinas.openheadunit.moto.trip.MotoTripLocationPolicy
import com.andrerinas.openheadunit.moto.trip.MotoTripAutoStartPolicy
import com.andrerinas.openheadunit.moto.trip.MotoTripTrackingService
import com.andrerinas.openheadunit.moto.units.MotoUnitConversion
import com.andrerinas.openheadunit.utils.BluetoothHelper
import com.andrerinas.openheadunit.utils.Settings
import java.util.Locale

/** Motorcycle-first launch shell; the original MainActivity still owns every AA connection path. */
class MotoDashboardActivity : AppCompatActivity() {
    private val skin by lazy { MotoSkinPalette.load(this) }
    private val BACKGROUND: Int get() = skin.background
    private val PANEL: Int get() = skin.panel
    private val PANEL_LIGHT: Int get() = skin.panelRaised
    private val PANEL_BORDER: Int get() = skin.border
    private val MUTED: Int get() = skin.muted
    private val ACCENT: Int get() = skin.accent

    private lateinit var speedValue: TextView
    private lateinit var speedUnitLabel: TextView
    private lateinit var gpsStatus: TextView
    private lateinit var clockValue: TextView
    private lateinit var tripDistanceValue: TextView
    private lateinit var tripDurationValue: TextView
    private lateinit var totalSummaryValue: TextView
    private lateinit var tripActionButton: TextView
    private lateinit var headsetButton: TextView
    private var appliedSkin: Settings.MotoSkin? = null
    private val headsetPreferences by lazy {
        getSharedPreferences("moto_helmet_settings", MODE_PRIVATE)
    }
    private var pendingTripStart = false
    private var locationPermissionRequestInFlight = false
    private var locationPermissionDenied = false
    private var tripStartRequestPending = false
    private var tripStartRequestElapsedMs = 0L
    private val tripAutoStartPolicy = MotoTripAutoStartPolicy()
    private val tripAutoStartPreferences by lazy {
        getSharedPreferences("moto_trip_auto_start", MODE_PRIVATE)
    }
    private var locationManager: LocationManager? = null
    private var gpsListenerRegistered = false
    private var lastGpsUpdateElapsedRealtime = 0L
    private var lastAcceptedGpsFixElapsedRealtimeNanos = 0L
    private val clockHandler = Handler(Looper.getMainLooper())
    private val clockTick = object : Runnable {
        override fun run() {
            if (::clockValue.isInitialized) {
                clockValue.text = android.text.format.DateFormat.getTimeFormat(this@MotoDashboardActivity)
                    .format(java.util.Date())
            }
            if (lastGpsUpdateElapsedRealtime > 0L &&
                SystemClock.elapsedRealtime() - lastGpsUpdateElapsedRealtime > GPS_STALE_AFTER_MS
            ) {
                speedValue.text = "—"
                gpsStatus.text = "GPS · kein aktueller Fix"
            }
            refreshTripSummary()
            clockHandler.postDelayed(this, 1_000L)
        }
    }

    private val locationPermissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            locationPermissionRequestInFlight = false
            if (granted) {
                locationPermissionDenied = false
                if (pendingTripStart) {
                    pendingTripStart = false
                    startTripTracking()
                } else {
                    startGpsUpdates()
                }
            } else {
                locationPermissionDenied = true
                pendingTripStart = false
                gpsStatus.text = "GPS-Berechtigung nicht erteilt"
                speedValue.text = "—"
            }
        }

    private val headsetStateReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED,
                BluetoothDevice.ACTION_ACL_CONNECTED,
                BluetoothDevice.ACTION_ACL_DISCONNECTED,
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> updateHeadsetShortcut()
            }
        }
    }

    private val blePresenceReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: Intent?) {
            if (intent?.action ==
                com.andrerinas.openheadunit.moto.bluetooth.MotoHeadsetPresenceService.ACTION_BLE_PRESENCE_CHANGED
            ) updateHeadsetShortcut()
        }
    }

    private val gpsListener = object : LocationListener {
        @Suppress("DEPRECATION")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

        override fun onProviderEnabled(provider: String) {
            if (provider != LocationManager.GPS_PROVIDER ||
                tripStartRequestPending ||
                MotoTripStore.snapshot(this@MotoDashboardActivity).isRunning
            ) return
            lastGpsUpdateElapsedRealtime = 0L
            lastAcceptedGpsFixElapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            tripAutoStartPolicy.reset()
            speedValue.text = "—"
            gpsStatus.text = "GPS · warte auf Fix"
        }

        override fun onProviderDisabled(provider: String) {
            if (provider != LocationManager.GPS_PROVIDER ||
                tripStartRequestPending ||
                MotoTripStore.snapshot(this@MotoDashboardActivity).isRunning
            ) return
            lastGpsUpdateElapsedRealtime = 0L
            lastAcceptedGpsFixElapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            tripAutoStartPolicy.reset()
            speedValue.text = "—"
            gpsStatus.text = "GPS am Gerät deaktiviert"
        }

        override fun onLocationChanged(location: Location) {
            // The foreground tracking service owns GPS while recording. A callback already queued
            // when this Activity removed its listener must not overwrite service-owned cockpit state.
            if (MotoTripStore.snapshot(this@MotoDashboardActivity).isRunning) return
            // Starting the foreground service transfers GPS ownership away from this Activity.
            // Ignore callbacks already queued by the old registration during that handoff;
            // otherwise they can trigger duplicate auto-start requests or repaint stale speed.
            if (tripStartRequestPending) return
            val nowElapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            // Check callback ordering before fix quality: even a stale/invalid delayed callback
            // must not erase a newer valid dashboard reading or reset its policy timeline.
            if (!MotoTripLocationPolicy.isNewerThan(
                    location.elapsedRealtimeNanos,
                    lastAcceptedGpsFixElapsedRealtimeNanos
                )
            ) return

            // Advance the watermark for every newer callback, but never into the future.
            // A tolerated provider timestamp skew must not suppress the next real-time fix.
            lastAcceptedGpsFixElapsedRealtimeNanos = minOf(
                location.elapsedRealtimeNanos,
                nowElapsedRealtimeNanos
            )
            val accuracyMeters = if (location.hasAccuracy()) location.accuracy else Float.NaN
            if (!MotoTripLocationPolicy.isUsableFix(
                    accuracyMeters = accuracyMeters,
                    fixElapsedRealtimeNanos = location.elapsedRealtimeNanos,
                    nowElapsedRealtimeNanos = nowElapsedRealtimeNanos,
                    latitude = location.latitude,
                    longitude = location.longitude
                )
            ) {
                lastGpsUpdateElapsedRealtime = 0L
                tripAutoStartPolicy.reset()
                speedValue.text = "—"
                gpsStatus.text = "GPS · veralteter oder ungenauer Fix"
                return
            }

            // Base dashboard staleness on the fix timestamp, not callback arrival: a delayed
            // but still admissible fix must not look fresh for another full stale window.
            // Keep the stale-reading timer on the local monotonic timeline even when
            // the provider reports a fix with the small future skew we explicitly tolerate.
            lastGpsUpdateElapsedRealtime = minOf(
                location.elapsedRealtimeNanos,
                nowElapsedRealtimeNanos
            ) / 1_000_000L
            val speedAccuracy = if (
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
                location.hasSpeedAccuracy()
            ) location.speedAccuracyMetersPerSecond else null
            val validatedSpeed = MotoDashboardSpeedPolicy.displayableSpeedKmh(
                speedMetersPerSecond = if (location.hasSpeed()) location.speed else Float.NaN,
                accuracyMeters = accuracyMeters,
                speedAccuracyMetersPerSecond = speedAccuracy
            )
            if (!MotoTripStore.snapshot(this@MotoDashboardActivity).isRunning) {
                when (tripAutoStartPolicy.observe(
                    speedKmh = if (location.hasSpeed()) location.speed * 3.6f else null,
                    accuracyMeters = accuracyMeters,
                    speedAccuracyMetersPerSecond = speedAccuracy,
                    fixElapsedRealtimeNanos = minOf(
                        location.elapsedRealtimeNanos,
                        nowElapsedRealtimeNanos
                    )
                )) {
                    MotoTripAutoStartPolicy.Event.START -> {
                        if (!tripAutoStartPreferences.getBoolean(KEY_AUTO_START_SUPPRESSED, false)) {
                            gpsStatus.text = "Fahrt erkannt · starte Aufzeichnung"
                            startTripTracking()
                        }
                    }
                    MotoTripAutoStartPolicy.Event.STOP_CONFIRMED -> {
                        // Keep a manual pause sticky through traffic and short GPS stops, but
                        // release it after a full confirmed stop so the next ride can auto-start.
                        tripAutoStartPreferences.edit()
                            .putBoolean(KEY_AUTO_START_SUPPRESSED, false)
                            .apply()
                        tripAutoStartPolicy.reset()
                    }
                    MotoTripAutoStartPolicy.Event.NONE -> Unit
                }
            }
            if (validatedSpeed != null) {
                renderSpeedKmh(validatedSpeed)
                gpsStatus.text = "GPS · Positionsgenauigkeit ausreichend"
            } else {
                speedValue.text = "—"
                gpsStatus.text = "GPS · warte auf ausreichend genaue Daten"
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingTripStart = savedInstanceState?.getBoolean(STATE_PENDING_TRIP_START) ?: false
        locationPermissionRequestInFlight =
            savedInstanceState?.getBoolean(STATE_PERMISSION_REQUEST_IN_FLIGHT) ?: false
        locationPermissionDenied =
            savedInstanceState?.getBoolean(STATE_PERMISSION_DENIED) ?: false
        tripStartRequestPending =
            savedInstanceState?.getBoolean(STATE_TRIP_START_REQUEST_PENDING) ?: false
        val nowElapsedRealtime = SystemClock.elapsedRealtime()
        val savedStartRequestTime =
            savedInstanceState?.getLong(STATE_TRIP_START_REQUEST_ELAPSED_MS, 0L) ?: 0L
        tripStartRequestElapsedMs = if (
            tripStartRequestPending && savedStartRequestTime in 1L..nowElapsedRealtime
        ) savedStartRequestTime else if (tripStartRequestPending) nowElapsedRealtime else 0L
        window.statusBarColor = BACKGROUND
        window.navigationBarColor = BACKGROUND
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        setContentView(buildDashboard())
        appliedSkin = App.provide(this).settings.motoSkin
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_PENDING_TRIP_START, pendingTripStart)
        outState.putBoolean(STATE_PERMISSION_REQUEST_IN_FLIGHT, locationPermissionRequestInFlight)
        outState.putBoolean(STATE_PERMISSION_DENIED, locationPermissionDenied)
        outState.putBoolean(STATE_TRIP_START_REQUEST_PENDING, tripStartRequestPending)
        if (tripStartRequestPending) {
            outState.putLong(STATE_TRIP_START_REQUEST_ELAPSED_MS, tripStartRequestElapsedMs)
        }
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        super.onStart()
        val filter = android.content.IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        }
        try {
            ContextCompat.registerReceiver(
                this,
                headsetStateReceiver,
                filter,
                // Bluetooth broadcasts may originate from the privileged Bluetooth process,
                // not the framework system UID. The receiver only refreshes real adapter state.
                ContextCompat.RECEIVER_EXPORTED
            )
        } catch (_: IllegalArgumentException) {
            // The receiver may still be registered after a rapid start transition.
        }
        try {
            ContextCompat.registerReceiver(
                this,
                blePresenceReceiver,
                android.content.IntentFilter(
                    com.andrerinas.openheadunit.moto.bluetooth.MotoHeadsetPresenceService.ACTION_BLE_PRESENCE_CHANGED
                ),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        } catch (_: IllegalArgumentException) {
            // Already registered during a rapid start transition.
        }
        updateHeadsetShortcut()
    }

    override fun onResume() {
        super.onResume()
        val selectedSkin = App.provide(this).settings.motoSkin
        if (appliedSkin != null && appliedSkin != selectedSkin) {
            appliedSkin = selectedSkin
            recreate()
            return
        }
        appliedSkin = selectedSkin
        clockHandler.removeCallbacks(clockTick)
        clockHandler.post(clockTick)
        updateSpeedUnitLabel()
        updateHeadsetShortcut()
        ensureGpsPermission()
    }

    override fun onPause() {
        stopGpsUpdates()
        clockHandler.removeCallbacks(clockTick)
        super.onPause()
    }

    override fun onStop() {
        try {
            unregisterReceiver(headsetStateReceiver)
        } catch (_: IllegalArgumentException) {
            // Not registered.
        }
        try {
            unregisterReceiver(blePresenceReceiver)
        } catch (_: IllegalArgumentException) {
            // Not registered.
        }
        super.onStop()
    }

    override fun onDestroy() {
        stopGpsUpdates()
        clockHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun buildDashboard(): View =
        if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            buildLandscapeDashboard()
        } else {
            buildPortraitDashboard()
        }

    private fun buildLandscapeDashboard(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setBackgroundColor(BACKGROUND)
        }

        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(text("MOTO HEADUNIT", 17f, skin.text, true), weightParams(1f))
        left.addView(header, LinearLayout.LayoutParams(-1, dp(40)))

        val tacho = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = panelBackground()
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        tacho.addView(text("GPS-GESCHWINDIGKEIT", 13f, MUTED, true))
        speedValue = text("—", 96f, skin.text, true).apply { includeFontPadding = false }
        tacho.addView(speedValue)
        speedUnitLabel = text("km/h", 22f, ACCENT, true)
        tacho.addView(speedUnitLabel)
        gpsStatus = text("GPS wird initialisiert …", 12f, MUTED)
        tacho.addView(gpsStatus)
        left.addView(tacho, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            topMargin = dp(6)
            bottomMargin = dp(8)
        })

        left.addView(actionButton("VERBINDUNG STARTEN", ACCENT, skin.accentText) {
            startActivity(Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_MOTO_START_CONNECTION, true))
        }, LinearLayout.LayoutParams(-1, dp(68)))

        root.addView(left, weightParams(1.35f, end = dp(8)))

        val right = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val rightHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        rightHeader.addView(text("UHRZEIT", 13f, MUTED, true), weightParams(1f))
        clockValue = text("--:--", 22f, ACCENT, true)
        rightHeader.addView(clockValue)
        right.addView(rightHeader, LinearLayout.LayoutParams(-1, dp(40)))

        val tripRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tripRow.addView(tripMetricPanel("FAHRTSTRECKE") { tripDistanceValue = it }, weightParams(1f, end = dp(5)))
        tripRow.addView(tripMetricPanel("FAHRTZEIT") { tripDurationValue = it }, weightParams(1f, start = dp(5)))
        right.addView(tripRow, LinearLayout.LayoutParams(-1, dp(68)).apply { topMargin = dp(6) })
        addTripControls(right, heightDp = 68)
        addTotalSummary(right)

        val featureRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        featureRow.addView(actionButton("MUSIKPLAYER", PANEL_LIGHT, skin.text) {
            startActivity(Intent(this, com.andrerinas.openheadunit.moto.media.MotoMediaPlayerActivity::class.java))
        }, weightParams(1f, end = dp(5)))
        featureRow.addView(actionButton(getString(com.andrerinas.openheadunit.R.string.moto_dashboard_radio), PANEL_LIGHT, skin.text) {
            startActivity(Intent(this, com.andrerinas.openheadunit.moto.radio.MotoRadioActivity::class.java))
        }, weightParams(1f, start = dp(5)))
        featureRow.addView(actionButton("WETTER · REGEN & WIND", PANEL_LIGHT, skin.text) {
            startActivity(Intent(this, com.andrerinas.openheadunit.moto.weather.MotoWeatherActivity::class.java))
        }, weightParams(1f, start = dp(5)))
        right.addView(featureRow, LinearLayout.LayoutParams(-1, dp(68)).apply { topMargin = dp(8) })

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        headsetButton = actionButton(getString(com.andrerinas.openheadunit.R.string.moto_dashboard_headset), PANEL_LIGHT, skin.text) {
            startActivity(Intent(this, com.andrerinas.openheadunit.moto.bluetooth.MotoHeadsetActivity::class.java))
        }
        bottom.addView(headsetButton, weightParams(1f, end = dp(5)))
        bottom.addView(actionButton("EINSTELLUNGEN", PANEL_LIGHT, skin.text) {
            startActivity(Intent(this, SettingsActivity::class.java))
        }, weightParams(1f, start = dp(5)))
        right.addView(bottom, LinearLayout.LayoutParams(-1, dp(64)).apply { topMargin = dp(8) })

        val rightScroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(right, android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        root.addView(rightScroll, weightParams(1f, start = dp(8)))
        return root
    }

    private fun buildPortraitDashboard(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(12), dp(20), dp(12))
            setBackgroundColor(BACKGROUND)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(text("MOTO HEADUNIT", 18f, skin.text, true), weightParams(1f))
        clockValue = text("--:--", 22f, ACCENT, true)
        header.addView(clockValue)
        root.addView(header, LinearLayout.LayoutParams(-1, dp(48)))

        val tacho = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = panelBackground()
            setPadding(dp(16), dp(8), dp(16), dp(8))
        }
        tacho.addView(text("GPS-GESCHWINDIGKEIT", 14f, MUTED, true))
        speedValue = text("—", 104f, skin.text, true).apply { includeFontPadding = false }
        tacho.addView(speedValue)
        speedUnitLabel = text("km/h", 24f, ACCENT, true)
        tacho.addView(speedUnitLabel)
        gpsStatus = text("GPS wird initialisiert …", 13f, MUTED)
        tacho.addView(gpsStatus)
        root.addView(tacho, LinearLayout.LayoutParams(-1, dp(220)).apply {
            topMargin = dp(8)
            bottomMargin = dp(8)
        })

        val tripRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tripRow.addView(tripMetricPanel("FAHRTSTRECKE") { tripDistanceValue = it }, weightParams(1f, end = dp(6)))
        tripRow.addView(tripMetricPanel("FAHRTZEIT") { tripDurationValue = it }, weightParams(1f, start = dp(6)))
        root.addView(tripRow, LinearLayout.LayoutParams(-1, dp(76)))
        addTripControls(root, heightDp = 68)
        addTotalSummary(root)

        val features = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        features.addView(actionButton("MUSIKPLAYER", PANEL_LIGHT, skin.text) {
            startActivity(Intent(this, com.andrerinas.openheadunit.moto.media.MotoMediaPlayerActivity::class.java))
        }, weightParams(1f, end = dp(6)))
        features.addView(actionButton(getString(com.andrerinas.openheadunit.R.string.moto_dashboard_radio), PANEL_LIGHT, skin.text) {
            startActivity(Intent(this, com.andrerinas.openheadunit.moto.radio.MotoRadioActivity::class.java))
        }, weightParams(1f, start = dp(6)))
        features.addView(actionButton("WETTER", PANEL_LIGHT, skin.text) {
            startActivity(Intent(this, com.andrerinas.openheadunit.moto.weather.MotoWeatherActivity::class.java))
        }, weightParams(1f, start = dp(6)))
        root.addView(features, LinearLayout.LayoutParams(-1, dp(76)).apply { topMargin = dp(8) })

        root.addView(actionButton("AUSGEWÄHLTE VERBINDUNG STARTEN", ACCENT, skin.accentText) {
            startActivity(Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_MOTO_START_CONNECTION, true))
        }, LinearLayout.LayoutParams(-1, dp(76)).apply { topMargin = dp(10) })

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        headsetButton = actionButton(getString(com.andrerinas.openheadunit.R.string.moto_dashboard_headset), PANEL_LIGHT, skin.text) {
            startActivity(Intent(this, com.andrerinas.openheadunit.moto.bluetooth.MotoHeadsetActivity::class.java))
        }
        bottom.addView(headsetButton, weightParams(1f, end = dp(6)))
        bottom.addView(actionButton("EINSTELLUNGEN", PANEL_LIGHT, skin.text) {
            startActivity(Intent(this, SettingsActivity::class.java))
        }, weightParams(1f, start = dp(6)))
        root.addView(bottom, LinearLayout.LayoutParams(-1, dp(64)).apply { topMargin = dp(8) })
        return ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(root, android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
            ))
        }
    }

    @SuppressLint("MissingPermission")
    private fun updateHeadsetShortcut() {
        if (!::headsetButton.isInitialized) return
        val defaultLabel = getString(com.andrerinas.openheadunit.R.string.moto_dashboard_headset)
        if (!BluetoothHelper.canReadPairedDevices(this)) {
            headsetButton.text = defaultLabel
            return
        }
        val preferredAddress = headsetPreferences.getString("preferred_address", null)
        if (preferredAddress.isNullOrBlank()) {
            headsetButton.text = getString(com.andrerinas.openheadunit.R.string.moto_dashboard_headset_not_selected)
            return
        }
        val device = try {
            BluetoothHelper.pairedDevicesOrEmpty(this).firstOrNull {
                it.address.equals(preferredAddress, ignoreCase = true)
            }
        } catch (_: Exception) {
            null
        }
        if (device == null) {
            headsetButton.text = getString(com.andrerinas.openheadunit.R.string.moto_dashboard_headset_not_paired)
            return
        }
        val connected = try {
            BluetoothHelper.deviceConnectionState(device)
        } catch (_: Exception) {
            null
        }
        val bleNearby = isPreferredHeadsetBleNearby()
        headsetButton.text = when {
            connected == true ->
                getString(com.andrerinas.openheadunit.R.string.moto_dashboard_headset_connected)
            bleNearby ->
                getString(com.andrerinas.openheadunit.R.string.moto_dashboard_headset_nearby)
            connected == false ->
                getString(com.andrerinas.openheadunit.R.string.moto_dashboard_headset_disconnected)
            else ->
                getString(com.andrerinas.openheadunit.R.string.moto_dashboard_headset_status_unknown)
        }
    }

    private fun isPreferredHeadsetBleNearby(): Boolean {
        val updatedAt = headsetPreferences.getLong(KEY_BLE_PRESENCE_UPDATED, 0L)
        val storedBootCount = headsetPreferences.getLong(KEY_BLE_PRESENCE_BOOT_COUNT, -1L)
        val currentBootCount = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            try {
                android.provider.Settings.Global.getInt(
                    contentResolver,
                    android.provider.Settings.Global.BOOT_COUNT,
                    -1
                ).toLong()
            } catch (_: Exception) {
                -1L
            }
        } else {
            -1L
        }
        return MotoHeadsetPresencePolicy.isNearby(
            blePresent = headsetPreferences.getBoolean(KEY_BLE_PRESENT, false),
            eventElapsedMillis = updatedAt,
            eventBootCount = storedBootCount,
            nowElapsedMillis = SystemClock.elapsedRealtime(),
            currentBootCount = currentBootCount
        )
    }

    private fun tripMetricPanel(title: String, onValueReady: (TextView) -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            background = panelBackground()
            setPadding(dp(12), dp(6), dp(12), dp(6))
            addView(text(title, 12f, MUTED, true))
            val value = text("0.0 km", 18f, skin.text, true)
            onValueReady(value)
            addView(value)
        }

    private fun addTotalSummary(parent: LinearLayout) {
        totalSummaryValue = text(
            getString(com.andrerinas.openheadunit.R.string.moto_total_summary, "0.0 km", "00:00:00"),
            12f,
            MUTED,
            true
        )
        parent.addView(totalSummaryValue, LinearLayout.LayoutParams(-1, dp(28)).apply {
            topMargin = dp(2)
        })
    }

    private fun addTripControls(parent: LinearLayout, heightDp: Int) {
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        tripActionButton = actionButton("FAHRT STARTEN", PANEL_LIGHT, skin.text) {
            toggleTripTracking()
        }
        controls.addView(tripActionButton, weightParams(1f, end = dp(5)))
        controls.addView(actionButton("RESET", PANEL_LIGHT, skin.text) {
            resetTripTracking()
        }, weightParams(1f, start = dp(5)))
        parent.addView(controls, LinearLayout.LayoutParams(-1, dp(heightDp)).apply {
            topMargin = dp(6)
        })
    }

    private fun refreshTripSummary() {
        if (!::tripDistanceValue.isInitialized ||
            !::tripDurationValue.isInitialized ||
            !::totalSummaryValue.isInitialized ||
            !::tripActionButton.isInitialized
        ) return

        val snapshot = MotoTripStore.snapshot(this)
        if (snapshot.isRunning) {
            tripStartRequestPending = false
            tripStartRequestElapsedMs = 0L
        } else if (tripStartRequestPending &&
            SystemClock.elapsedRealtime() - tripStartRequestElapsedMs > TRIP_START_REQUEST_TIMEOUT_MS
        ) {
            tripStartRequestPending = false
            tripStartRequestElapsedMs = 0L
        }
        tripDistanceValue.text = formatTripDistance(snapshot.distanceMeters)
        tripDurationValue.text = formatDuration(snapshot.elapsedMillis)
        totalSummaryValue.text = getString(
            com.andrerinas.openheadunit.R.string.moto_total_summary,
            formatTripDistance(snapshot.totalDistanceMeters),
            formatDuration(snapshot.totalElapsedMillis)
        )
        tripActionButton.text = if (snapshot.isRunning) "FAHRT PAUSIEREN" else "FAHRT STARTEN"

        if (snapshot.isRunning) {
            stopGpsUpdates()
            renderSpeedKmh(snapshot.speedKmh)
            gpsStatus.text = when {
                !snapshot.gpsProviderEnabled -> "GPS am Gerät deaktiviert"
                snapshot.speedKmh != null -> "GPS · Fahrtmessung aktiv"
                else -> "GPS · warte auf Fix"
            }
        } else {
            if (!tripStartRequestPending &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED
            ) {
                startGpsUpdates()
            }
            if (lastGpsUpdateElapsedRealtime > 0L &&
                SystemClock.elapsedRealtime() - lastGpsUpdateElapsedRealtime > GPS_STALE_AFTER_MS
            ) {
                speedValue.text = "—"
                gpsStatus.text = "GPS · kein aktueller Fix"
            }
        }
    }

    private fun updateSpeedUnitLabel() {
        if (!::speedUnitLabel.isInitialized) return
        speedUnitLabel.text = MotoUnitConversion.speedLabel(App.provide(this).settings.motoSpeedUnit)
    }

    private fun renderSpeedKmh(speedKmh: Int?) {
        if (!::speedValue.isInitialized) return
        updateSpeedUnitLabel()
        if (speedKmh == null) {
            speedValue.text = "—"
            return
        }
        val displaySpeed = MotoUnitConversion.speedFromKmh(
            speedKmh, App.provide(this).settings.motoSpeedUnit
        )
        speedValue.text = String.format(Locale.getDefault(), "%.0f", displaySpeed)
    }

    private fun formatTripDistance(distanceMeters: Double): String {
        val settings = App.provide(this).settings
        val unit = settings.motoDistanceUnit
        val value = MotoUnitConversion.distanceFromMeters(distanceMeters, unit)
        val label = MotoUnitConversion.distanceLabel(unit)
        return String.format(Locale.getDefault(), "%.1f %s", value, label)
    }

    private fun formatDuration(durationMillis: Long): String {
        val totalSeconds = (durationMillis.coerceAtLeast(0L) / 1_000L)
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)
    }

    private fun toggleTripTracking() {
        val snapshot = MotoTripStore.snapshot(this)
        if (snapshot.isRunning) {
            tripAutoStartPreferences.edit().putBoolean(KEY_AUTO_START_SUPPRESSED, true).apply()
            tripAutoStartPolicy.reset()
            sendTripServiceAction(MotoTripTrackingService.ACTION_PAUSE)
            refreshTripSummary()
            return
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            pendingTripStart = true
            locationPermissionDenied = false
            requestLocationPermission()
            return
        }
        startTripTracking()
    }

    private fun startTripTracking() {
        tripAutoStartPreferences.edit().putBoolean(KEY_AUTO_START_SUPPRESSED, false).apply()
        tripAutoStartPolicy.reset()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            gpsStatus.text = "GPS-Berechtigung nicht erteilt"
            return
        }
        stopGpsUpdates()
        tripStartRequestPending = true
        tripStartRequestElapsedMs = SystemClock.elapsedRealtime()
        sendTripServiceAction(MotoTripTrackingService.ACTION_START)
        refreshTripSummary()
    }

    private fun resetTripTracking() {
        AlertDialog.Builder(this)
            .setTitle("Fahrtzähler zurücksetzen?")
            .setMessage(com.andrerinas.openheadunit.R.string.moto_trip_reset_message)
            .setNegativeButton("Abbrechen", null)
            .setPositiveButton("Zurücksetzen") { _, _ ->
                // Reset is an explicit override only after confirmation. Cancelling the dialog
                // must not silently clear a rider's manual-pause protection against auto-start.
                tripAutoStartPreferences.edit().putBoolean(KEY_AUTO_START_SUPPRESSED, false).apply()
                tripAutoStartPolicy.reset()
                if (MotoTripStore.snapshot(this).isRunning) {
                    sendTripServiceAction(MotoTripTrackingService.ACTION_RESET)
                } else {
                    MotoTripStore.reset(this)
                }
                refreshTripSummary()
            }
            .show()
    }

    private fun sendTripServiceAction(action: String) {
        val intent = Intent(this, MotoTripTrackingService::class.java).setAction(action)
        try {
            // Only actions that will immediately promote to a location FGS use
            // startForegroundService. Pause is a short operation; reset is delivered
            // to an already-running FGS or handled briefly while this Activity is visible.
            if (action == MotoTripTrackingService.ACTION_START ||
                action == MotoTripTrackingService.ACTION_RESTORE
            ) {
                ContextCompat.startForegroundService(this, intent)
            } else {
                startService(intent)
            }
        } catch (_: SecurityException) {
            if (action == MotoTripTrackingService.ACTION_START ||
                action == MotoTripTrackingService.ACTION_RESTORE
            ) {
                tripStartRequestPending = false
                tripStartRequestElapsedMs = 0L
            }
            gpsStatus.text = "GPS-Fahrtmessung darf nicht gestartet werden"
        } catch (_: IllegalStateException) {
            if (action == MotoTripTrackingService.ACTION_START ||
                action == MotoTripTrackingService.ACTION_RESTORE
            ) {
                tripStartRequestPending = false
                tripStartRequestElapsedMs = 0L
            }
            gpsStatus.text = "Fahrtmessung kann gerade nicht gestartet werden"
        }
    }

    private fun infoPanel(title: String, value: String): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            background = panelBackground()
            setPadding(dp(12), dp(8), dp(12), dp(8))
            addView(text(title, 12f, MUTED, true))
            addView(text(value, 14f, skin.text))
        }

    private fun actionButton(label: String, bg: Int, fg: Int, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(if (bg == ACCENT) skin.accentText else fg)
            background = skin.controlBackground(this@MotoDashboardActivity, fillColor = bg, cornerRadiusDp = 16f)
            isClickable = true
            isFocusable = true
            minHeight = dp(64)
            contentDescription = label
            setOnClickListener { action() }
        }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun panelBackground() = GradientDrawable().apply {
        setColor(PANEL)
        cornerRadius = dp(14).toFloat()
        setStroke(dp(1), PANEL_BORDER)
    }

    private fun weightParams(weight: Float, start: Int = 0, end: Int = 0) =
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, weight).apply {
            marginStart = start
            marginEnd = end
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun ensureGpsPermission() {
        val permission = Manifest.permission.ACCESS_FINE_LOCATION
        if (ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) {
            if (MotoTripStore.snapshot(this).isRunning) {
                stopGpsUpdates()
                sendTripServiceAction(MotoTripTrackingService.ACTION_RESTORE)
                refreshTripSummary()
            } else {
                // Refresh the pending-start timeout before reclaiming GPS ownership. A
                // recreated dashboard must not register its own listener while the foreground
                // tracking-service start request is still in flight.
                refreshTripSummary()
            }
        } else {
            gpsStatus.text = "GPS-Berechtigung wird benötigt"
            if (!locationPermissionDenied) requestLocationPermission()
        }
    }

    private fun requestLocationPermission() {
        if (locationPermissionRequestInFlight) return
        locationPermissionRequestInFlight = true
        locationPermissionRequest.launch(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    @SuppressLint("MissingPermission")
    private fun startGpsUpdates() {
        if (MotoTripStore.snapshot(this).isRunning) return
        if (gpsListenerRegistered) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = getSystemService(LOCATION_SERVICE) as? LocationManager ?: run {
            gpsStatus.text = "GPS-Dienst nicht verfügbar"
            return
        }
        locationManager = manager
        try {
            // Keep the listener registered even while GPS is switched off. The provider callback
            // below can then refresh the cockpit as soon as the rider enables GPS again.
            speedValue.text = "—"
            lastGpsUpdateElapsedRealtime = 0L
            lastAcceptedGpsFixElapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            manager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER, 1_000L, 0f, gpsListener, Looper.getMainLooper()
            )
            // Mark the registration immediately. A provider-state query can fail independently
            // after Android has already accepted the listener; treating that as registration
            // failure would allow duplicate listeners on the next dashboard refresh.
            gpsListenerRegistered = true
            val providerEnabled = try {
                manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
            } catch (_: SecurityException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
            gpsStatus.text = when (providerEnabled) {
                true -> "GPS · warte auf Fix"
                false -> "GPS am Gerät deaktiviert"
                null -> "GPS · Providerstatus nicht verfügbar"
            }
        } catch (_: SecurityException) {
            gpsStatus.text = "GPS-Zugriff nicht verfügbar"
        } catch (_: IllegalArgumentException) {
            gpsStatus.text = "GPS-Provider nicht verfügbar"
        }
    }

    private fun stopGpsUpdates() {
        if (!gpsListenerRegistered) return
        try {
            locationManager?.removeUpdates(gpsListener)
        } catch (_: SecurityException) {
            // Location permission may have been revoked while the dashboard was visible.
        } catch (_: IllegalArgumentException) {
            // Android may already have invalidated the provider registration.
        }
        gpsListenerRegistered = false
    }

    private fun openBluetoothSettings() {
        try {
            startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS))
        } catch (_: Exception) {
            startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
        }
    }

    companion object {
        private const val STATE_PENDING_TRIP_START = "moto_pending_trip_start"
        private const val STATE_PERMISSION_REQUEST_IN_FLIGHT = "moto_permission_request_in_flight"
        private const val STATE_PERMISSION_DENIED = "moto_permission_denied"
        private const val STATE_TRIP_START_REQUEST_PENDING = "moto_trip_start_request_pending"
        private const val STATE_TRIP_START_REQUEST_ELAPSED_MS = "moto_trip_start_request_elapsed_ms"
        private const val GPS_STALE_AFTER_MS = 10_000L
        private const val TRIP_START_REQUEST_TIMEOUT_MS = 10_000L
        private const val KEY_AUTO_START_SUPPRESSED = "manual_pause_until_next_stop"
        private const val KEY_AUTO_RECONNECT = "auto_reconnect"
        private const val KEY_BLE_PRESENT = "preferred_ble_present"
        private const val KEY_BLE_PRESENCE_UPDATED = "preferred_ble_presence_updated_elapsed"
        private const val KEY_BLE_PRESENCE_BOOT_COUNT = "preferred_ble_presence_boot_count"
    }
}
