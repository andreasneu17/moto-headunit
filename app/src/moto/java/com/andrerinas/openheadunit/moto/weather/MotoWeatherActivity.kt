package com.andrerinas.openheadunit.moto.weather

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.andrerinas.openheadunit.App
import com.andrerinas.openheadunit.moto.units.MotoUnitConversion
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** Hourly motorcycle weather view. Open-Meteo attribution is visible in-app. */
class MotoWeatherActivity : AppCompatActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var content: LinearLayout
    private lateinit var status: TextView
    private val prefs by lazy { getSharedPreferences("moto_weather_cache", MODE_PRIVATE) }

    private val permissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) loadWeather() else status.text = "Standortfreigabe wird für die Wetterprognose benötigt."
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(10, 15, 23)
        window.navigationBarColor = Color.rgb(10, 15, 23)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
            setBackgroundColor(Color.rgb(10, 15, 23))
        }
        content.addView(label("WETTER · STUNDENPROGNOSE", 22f, Color.WHITE, true),
            LinearLayout.LayoutParams(-1, dp(58)))
        status = label("Wetterdaten werden geladen …", 15f, Color.LTGRAY)
        content.addView(status, LinearLayout.LayoutParams(-1, dp(54)))
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(content) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(10, 15, 23))
            addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(button("ZURÜCK ZUM COCKPIT") { finish() },
                LinearLayout.LayoutParams(-1, dp(76)).apply { topMargin = dp(8) })
        }
        setContentView(root)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        ) loadWeather() else permissionRequest.launch(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    override fun onDestroy() {
        // Do not keep an Activity-owned worker alive after leaving the weather screen.
        // Interrupt an in-flight request; its bounded connect/read timeouts remain the fallback.
        worker.shutdownNow()
        super.onDestroy()
    }

    private fun loadWeather() {
        val manager = getSystemService(LOCATION_SERVICE) as? android.location.LocationManager
        val location = try {
            manager?.let { locationManager ->
                locationManager.getProviders(true)
                    .mapNotNull { provider ->
                        // Providers can disappear between enumeration and lookup (for example
                        // when GPS is toggled). Skip that provider instead of aborting the screen.
                        try {
                            locationManager.getLastKnownLocation(provider)
                        } catch (_: IllegalArgumentException) {
                            null
                        }
                    }
                    .filter { candidate ->
                        MotoWeatherCachePolicy.isRecentLocationFix(
                            fixElapsedNanos = candidate.elapsedRealtimeNanos,
                            nowElapsedNanos = android.os.SystemClock.elapsedRealtimeNanos(),
                            maxAgeNanos = MAX_LOCATION_AGE_NANOS
                        ) && MotoWeatherCachePolicy.isUsableLocation(
                            latitude = candidate.latitude,
                            longitude = candidate.longitude,
                            hasAccuracy = candidate.hasAccuracy(),
                            accuracyMeters = candidate.accuracy,
                            maxAccuracyMeters = MAX_LOCATION_ACCURACY_METERS
                        )
                    }
                    .maxByOrNull { it.elapsedRealtimeNanos }
            }
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
        if (location == null) {
            status.text = "Keine aktuelle, ausreichend genaue Position verfügbar. Bitte GPS-Fix abwarten und Wetter erneut öffnen."
            return
        }
        val lat = String.format(Locale.US, "%.2f", location.latitude)
        val lon = String.format(Locale.US, "%.2f", location.longitude)
        val cached = prefs.getString("payload", null)
        val cachedAt = prefs.getLong("saved_at", 0L)
        val cacheMatchesLocation = cached != null && prefs.getString("coords", "") == "$lat,$lon"
        val cacheIsFresh = cacheMatchesLocation &&
            MotoWeatherCachePolicy.isFresh(cachedAt, System.currentTimeMillis(), CACHE_TTL_MS)
        // Keep a bounded offline fallback: weather older than six hours can be
        // misleading even when its JSON is structurally valid.
        val cacheIsUsableOffline = cacheMatchesLocation &&
            MotoWeatherCachePolicy.isFresh(cachedAt, System.currentTimeMillis(), OFFLINE_CACHE_MAX_AGE_MS)
        val validatedCachedForecast = if (cacheIsUsableOffline && cached != null) {
            try {
                validateForecastPayload(cached)
                cached
            } catch (_: Exception) {
                prefs.edit().remove("payload").remove("coords").remove("saved_at").apply()
                null
            }
        } else null
        if (cacheIsFresh && validatedCachedForecast != null) {
            renderForecast(
                validatedCachedForecast,
                "Aktualisiert: " + android.text.format.DateFormat.format("HH:mm", cachedAt)
            )
        } else {
            status.text = "Prognose für deine aktuelle Position wird abgerufen …"
        }
        worker.execute {
            try {
                val url = URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&hourly=temperature_2m,precipitation_probability,precipitation,wind_speed_10m,wind_gusts_10m&forecast_days=2&timezone=auto&temperature_unit=celsius&wind_speed_unit=kmh&precipitation_unit=mm&timeformat=unixtime")
                val connection = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000; readTimeout = 12_000; requestMethod = "GET"
                }
                val payload = try {
                    val responseCode = connection.responseCode
                    if (responseCode !in 200..299) {
                        throw IOException("Weather service returned HTTP $responseCode")
                    }
                    connection.inputStream.use { input -> readBounded(input, MAX_RESPONSE_BYTES) }
                } finally {
                    connection.disconnect()
                }
                // Reject HTTP-200 error documents and incomplete payloads before caching;
                // otherwise one malformed response could poison the offline cache for 30 minutes.
                validateForecastPayload(payload)
                // A request may outlive Activity teardown when blocking network I/O ignores
                // interruption. Do not let that stale response overwrite the location cache.
                if (isFinishing || isDestroyed || Thread.currentThread().isInterrupted) {
                    return@execute
                }
                prefs.edit().putString("payload", payload).putString("coords", "$lat,$lon")
                    .putLong("saved_at", System.currentTimeMillis()).apply()
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    renderForecast(payload, "Gerade aktualisiert · Standortgenauigkeit abhängig vom GPS")
                }
            } catch (_: Exception) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (validatedCachedForecast == null) {
                        status.text = "Wetter momentan nicht erreichbar. Bitte Verbindung prüfen."
                    } else {
                        status.text = "Offline · zeige gespeicherte Prognose."
                        renderForecast(validatedCachedForecast, "Offline · zuletzt gespeicherte Prognose")
                    }
                }
            }
        }
    }

    /** Ensure the response has the hourly fields required by the renderer before caching it. */
    private fun validateForecastPayload(payload: String) {
        val hourly = JSONObject(payload).getJSONObject("hourly")
        val requiredArrays = arrayOf(
            "time", "temperature_2m", "precipitation_probability",
            "precipitation", "wind_speed_10m", "wind_gusts_10m"
        )
        val expectedCount = hourly.getJSONArray("time").length()
        if (expectedCount == 0) {
            throw IOException("Weather response contains no hourly data")
        }
        for (key in requiredArrays) {
            val values = hourly.getJSONArray(key)
            if (values.length() != expectedCount) {
                throw IOException("Weather response has incomplete hourly data: $key")
            }
            if (key == "time") {
                var previousTime: Long? = null
                for (index in 0 until values.length()) {
                    val timestamp = values.optLong(index, Long.MIN_VALUE)
                    // The renderer converts every epoch value to java.time.Instant. Keep
                    // provider/cache data inside a realistic calendar range so corrupt values
                    // cannot trigger DateTimeException while building the forecast rows.
                    if (timestamp !in MIN_FORECAST_EPOCH_SECONDS..MAX_FORECAST_EPOCH_SECONDS ||
                        (previousTime != null && timestamp <= previousTime)
                    ) {
                        throw IOException("Weather response contains invalid or unordered forecast timestamps")
                    }
                    previousTime = timestamp
                }
            } else {
                for (index in 0 until values.length()) {
                    val measurement = values.optDouble(index, Double.NaN)
                    val inExpectedRange = when (key) {
                        "temperature_2m" -> measurement in -100.0..70.0
                        "precipitation_probability" -> measurement in 0.0..100.0
                        "precipitation" -> measurement in 0.0..500.0
                        "wind_speed_10m" -> measurement in 0.0..400.0
                        "wind_gusts_10m" -> measurement in 0.0..500.0
                        else -> false
                    }
                    if (!measurement.isFinite() || !inExpectedRange) {
                        throw IOException("Weather response contains an invalid measurement: $key")
                    }
                }
            }
        }
    }

    /** Read a bounded response so an unexpected server payload cannot exhaust memory. */
    private fun readBounded(input: InputStream, maxBytes: Int): String {
        require(maxBytes >= 0) { "maxBytes must not be negative" }
        val output = ByteArrayOutputStream(minOf(maxBytes, 8_192))
        val buffer = ByteArray(8_192)
        while (true) {
            val remaining = maxBytes - output.size()
            // Read at most one byte beyond the limit so an oversized response is rejected
            // without buffering its full contents.
            val count = input.read(buffer, 0, minOf(buffer.size, remaining + 1))
            if (count < 0) break
            if (count > remaining) throw IOException("Weather response is too large")
            if (count == 0) {
                // Avoid a tight loop if a wrapped stream reports no progress for a bulk read.
                val singleByte = input.read()
                if (singleByte < 0) break
                if (remaining == 0) throw IOException("Weather response is too large")
                output.write(singleByte)
            } else {
                output.write(buffer, 0, count)
            }
        }
        return output.toString(Charsets.UTF_8.name())
    }

    private fun renderForecast(payload: String, message: String) {
        try {
            val hourly = JSONObject(payload).getJSONObject("hourly")
            val times = hourly.getJSONArray("time")
            val temperatures = hourly.getJSONArray("temperature_2m")
            val probabilities = hourly.getJSONArray("precipitation_probability")
            val rain = hourly.getJSONArray("precipitation")
            val wind = hourly.getJSONArray("wind_speed_10m")
            val gusts = hourly.getJSONArray("wind_gusts_10m")
            content.removeViews(2, (content.childCount - 2).coerceAtLeast(0))
            status.text = message
            val forecastZone = try {
                ZoneId.of(JSONObject(payload).optString("timezone").ifBlank {
                    ZoneId.systemDefault().id
                })
            } catch (_: Exception) { ZoneId.systemDefault() }
            // Open-Meteo normally returns equally sized arrays. Keep rendering safe if a
            // partial or malformed response contains fewer measurements than timestamps.
            val forecastCount = minOf(
                times.length(), temperatures.length(), probabilities.length(),
                rain.length(), wind.length(), gusts.length()
            )
            // Unix timestamps remain unambiguous across daylight-saving transitions.
            // Convert each one with the forecast's IANA zone for the rider-facing local time.
            val nowEpochSeconds = java.time.Instant.now().epochSecond
            val start = (0 until forecastCount).firstOrNull {
                times.optLong(it, Long.MIN_VALUE) >= nowEpochSeconds
            } ?: forecastCount
            val hourFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
            val speedUnit = App.provide(this).settings.motoSpeedUnit
            val speedLabel = MotoUnitConversion.speedLabel(speedUnit)
            if (forecastCount == 0) {
                status.text = "Keine vollständigen Vorhersagedaten verfügbar."
            } else if (start >= forecastCount) {
                status.text = "Keine aktuellen Vorhersagestunden verfügbar."
            }
            val end = minOf(forecastCount, start + 18)
            for (i in start until end) {
                val time = java.time.Instant.ofEpochSecond(times.getLong(i))
                    .atZone(forecastZone)
                    .format(hourFormatter)
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    background = GradientDrawable().apply {
                        setColor(Color.rgb(24, 34, 47)); cornerRadius = dp(12).toFloat()
                    }
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                }
                row.addView(label(time, 16f, Color.WHITE, true), LinearLayout.LayoutParams(dp(54), dp(48)))
                val rainMm = String.format(Locale.getDefault(), "%.1f", rain.optDouble(i))
                val windSpeed = MotoUnitConversion.speedFromKmh(
                    wind.optDouble(i), speedUnit
                )
                val windGust = MotoUnitConversion.speedFromKmh(
                    gusts.optDouble(i), speedUnit
                )
                val windText = String.format(
                    Locale.getDefault(),
                    "%.0f %s · Böen %.0f %s",
                    windSpeed,
                    speedLabel,
                    windGust,
                    speedLabel
                )
                val details = "🌡 " + temperatures.optDouble(i).roundToInt() + "°   ☔ " +
                    probabilities.optInt(i) + "% (" + rainMm + " mm)\n💨 " + windText
                row.addView(label(details, 14f, Color.rgb(220, 229, 239)),
                    LinearLayout.LayoutParams(0, -2, 1f))
                content.addView(row, LinearLayout.LayoutParams(-1, dp(66)).apply { bottomMargin = dp(7) })
            }
            content.addView(label("Wetterdaten: Open-Meteo", 13f, Color.LTGRAY), LinearLayout.LayoutParams(-1, dp(36)))
            content.getChildAt(content.childCount - 1).setOnClickListener {
                startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://open-meteo.com/")))
            }
        } catch (_: Exception) { status.text = "Wetterdaten konnten nicht gelesen werden." }
    }

    private fun button(value: String, action: () -> Unit) = label(value, 18f, Color.WHITE, true).apply {
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            setColor(Color.rgb(25, 115, 190)); cornerRadius = dp(16).toFloat()
        }
        minHeight = dp(72); isClickable = true; isFocusable = true
        setOnClickListener { action() }
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value; textSize = size; setTextColor(color); gravity = Gravity.CENTER_VERTICAL
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(5), 0, dp(5), 0)
        }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val MIN_FORECAST_EPOCH_SECONDS = 946_684_800L // 2000-01-01 UTC
        private const val MAX_FORECAST_EPOCH_SECONDS = 4_102_444_800L // 2100-01-01 UTC
        private const val MAX_RESPONSE_BYTES = 1_048_576
        private const val CACHE_TTL_MS = 30L * 60L * 1000L
        private const val OFFLINE_CACHE_MAX_AGE_MS = 6L * 60L * 60L * 1000L
        private const val MAX_LOCATION_AGE_NANOS = 15L * 60L * 1_000_000_000L
        private const val MAX_LOCATION_ACCURACY_METERS = 1_000f
    }
}
