package com.andrerinas.openheadunit.moto.dashboard

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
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
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.andrerinas.openheadunit.main.MainActivity
import com.andrerinas.openheadunit.main.SettingsActivity

/** Motorcycle-first launch shell; the original MainActivity still owns every AA connection path. */
class MotoDashboardActivity : AppCompatActivity() {
    private lateinit var speedValue: TextView
    private lateinit var gpsStatus: TextView
    private lateinit var clockValue: TextView
    private var locationManager: LocationManager? = null
    private var gpsListenerRegistered = false
    private var lastGpsUpdateElapsedRealtime = 0L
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
            clockHandler.postDelayed(this, 1_000L)
        }
    }

    private val locationPermissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startGpsUpdates() else {
                gpsStatus.text = "GPS-Berechtigung nicht erteilt"
                speedValue.text = "—"
            }
        }

    private val gpsListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            lastGpsUpdateElapsedRealtime = SystemClock.elapsedRealtime()
            if (location.hasSpeed()) {
                speedValue.text = (location.speed * 3.6f).toInt().coerceAtLeast(0).toString()
                gpsStatus.text = if (location.hasAccuracy()) {
                    "GPS · Positionsgenauigkeit verfügbar"
                } else {
                    "GPS · Geschwindigkeit verfügbar"
                }
            } else {
                speedValue.text = "—"
                gpsStatus.text = "GPS · noch kein Geschwindigkeitswert"
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(8, 13, 18)
        window.navigationBarColor = Color.rgb(8, 13, 18)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        setContentView(buildDashboard())
    }

    override fun onResume() {
        super.onResume()
        clockHandler.removeCallbacks(clockTick)
        clockHandler.post(clockTick)
        ensureGpsPermission()
    }

    override fun onPause() {
        stopGpsUpdates()
        clockHandler.removeCallbacks(clockTick)
        super.onPause()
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
            setBackgroundColor(Color.rgb(8, 13, 18))
        }

        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(text("MOTO HEADUNIT", 17f, Color.WHITE, true), weightParams(1f))
        left.addView(header, LinearLayout.LayoutParams(-1, dp(40)))

        val tacho = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = panelBackground()
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        tacho.addView(text("GPS-GESCHWINDIGKEIT", 13f, MUTED, true))
        speedValue = text("—", 96f, Color.WHITE, true).apply { includeFontPadding = false }
        tacho.addView(speedValue)
        tacho.addView(text("km/h", 22f, ACCENT, true))
        gpsStatus = text("GPS wird initialisiert …", 12f, MUTED)
        tacho.addView(gpsStatus)
        left.addView(tacho, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            topMargin = dp(6)
            bottomMargin = dp(8)
        })

        left.addView(actionButton("VERBINDUNG STARTEN", ACCENT, Color.BLACK) {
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
        tripRow.addView(infoPanel("TAGES-KM", "Noch nicht aktiv"), weightParams(1f, end = dp(5)))
        tripRow.addView(infoPanel("FAHRTZEIT", "Noch nicht aktiv"), weightParams(1f, start = dp(5)))
        right.addView(tripRow, LinearLayout.LayoutParams(-1, dp(68)).apply { topMargin = dp(6) })

        val featureRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        featureRow.addView(infoPanel("MUSIK / RADIO", "In Entwicklung"), weightParams(1f, end = dp(5)))
        featureRow.addView(infoPanel("HELM-HEADSET", "System-Pairing"), weightParams(1f, start = dp(5)))
        right.addView(featureRow, LinearLayout.LayoutParams(-1, dp(68)).apply { topMargin = dp(8) })

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        bottom.addView(actionButton("BLUETOOTH", PANEL_LIGHT, Color.WHITE) {
            openBluetoothSettings()
        }, weightParams(1f, end = dp(5)))
        bottom.addView(actionButton("EINSTELLUNGEN", PANEL_LIGHT, Color.WHITE) {
            startActivity(Intent(this, SettingsActivity::class.java))
        }, weightParams(1f, start = dp(5)))
        right.addView(bottom, LinearLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(8) })

        root.addView(right, weightParams(1f, start = dp(8)))
        return root
    }

    private fun buildPortraitDashboard(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(12), dp(20), dp(12))
            setBackgroundColor(Color.rgb(8, 13, 18))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(text("MOTO HEADUNIT", 18f, Color.WHITE, true), weightParams(1f))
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
        speedValue = text("—", 104f, Color.WHITE, true).apply { includeFontPadding = false }
        tacho.addView(speedValue)
        tacho.addView(text("km/h", 24f, ACCENT, true))
        gpsStatus = text("GPS wird initialisiert …", 13f, MUTED)
        tacho.addView(gpsStatus)
        root.addView(tacho, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            topMargin = dp(8)
            bottomMargin = dp(8)
        })

        val tripRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tripRow.addView(infoPanel("TAGESKILOMETER", "Noch nicht aktiv"), weightParams(1f, end = dp(6)))
        tripRow.addView(infoPanel("FAHRTZEIT", "Noch nicht aktiv"), weightParams(1f, start = dp(6)))
        root.addView(tripRow, LinearLayout.LayoutParams(-1, dp(76)))

        val features = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        features.addView(infoPanel("MUSIK & RADIO", "In Entwicklung"), weightParams(1f, end = dp(6)))
        features.addView(infoPanel("HELM-HEADSET", "System-Pairing"), weightParams(1f, start = dp(6)))
        root.addView(features, LinearLayout.LayoutParams(-1, dp(76)).apply { topMargin = dp(8) })

        root.addView(actionButton("AUSGEWÄHLTE VERBINDUNG STARTEN", ACCENT, Color.BLACK) {
            startActivity(Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_MOTO_START_CONNECTION, true))
        }, LinearLayout.LayoutParams(-1, dp(76)).apply { topMargin = dp(10) })

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        bottom.addView(actionButton("BLUETOOTH / HELM", PANEL_LIGHT, Color.WHITE) {
            openBluetoothSettings()
        }, weightParams(1f, end = dp(6)))
        bottom.addView(actionButton("EINSTELLUNGEN", PANEL_LIGHT, Color.WHITE) {
            startActivity(Intent(this, SettingsActivity::class.java))
        }, weightParams(1f, start = dp(6)))
        root.addView(bottom, LinearLayout.LayoutParams(-1, dp(64)).apply { topMargin = dp(8) })
        return root
    }

    private fun infoPanel(title: String, value: String): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            background = panelBackground()
            setPadding(dp(12), dp(8), dp(12), dp(8))
            addView(text(title, 12f, MUTED, true))
            addView(text(value, 14f, Color.WHITE))
        }

    private fun actionButton(label: String, bg: Int, fg: Int, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(fg)
            background = GradientDrawable().apply { setColor(bg); cornerRadius = dp(16).toFloat() }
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
            startGpsUpdates()
        } else {
            gpsStatus.text = "GPS-Berechtigung wird benötigt"
            locationPermissionRequest.launch(permission)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startGpsUpdates() {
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
            if (!manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                gpsStatus.text = "GPS am Gerät deaktiviert"
                return
            }
            speedValue.text = "—"
            lastGpsUpdateElapsedRealtime = 0L
            manager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER, 1_000L, 0f, gpsListener, Looper.getMainLooper()
            )
            gpsListenerRegistered = true
            gpsStatus.text = "GPS · warte auf Fix"
        } catch (_: SecurityException) {
            gpsStatus.text = "GPS-Zugriff nicht verfügbar"
        } catch (_: IllegalArgumentException) {
            gpsStatus.text = "GPS-Provider nicht verfügbar"
        }
    }

    private fun stopGpsUpdates() {
        if (!gpsListenerRegistered) return
        try { locationManager?.removeUpdates(gpsListener) } catch (_: SecurityException) { }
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
        private const val GPS_STALE_AFTER_MS = 10_000L
        private val ACCENT = Color.rgb(255, 194, 71)
        private val MUTED = Color.rgb(164, 179, 191)
        private val PANEL = Color.rgb(21, 32, 43)
        private val PANEL_LIGHT = Color.rgb(39, 55, 68)
        private val PANEL_BORDER = Color.rgb(64, 82, 98)
    }
}
