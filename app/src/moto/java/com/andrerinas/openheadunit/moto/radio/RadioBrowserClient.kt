package com.andrerinas.openheadunit.moto.radio

import android.content.Context
import android.net.Uri
import com.andrerinas.openheadunit.R
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.io.ByteArrayOutputStream
import java.io.InterruptedIOException
import java.io.InputStream
import java.net.InetAddress
import java.net.URL
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Radio Browser client.
 *
 * Uses the project's documented DNS mirror discovery first, the JSON mirror list as a fallback,
 * and finally the round-robin hostname. Search responses are cached locally so the last results
 * remain available when a rider temporarily loses mobile coverage.
 */
internal object RadioBrowserClient {
    private val searchLock = Any()
    private var activeSearchCancellation: RadioBrowserSearchCancellation? = null

    // Radio Browser click analytics must never create an unbounded number of threads
    // when a rider rapidly switches stations. Old queued clicks are disposable.
    private val analyticsExecutor = ThreadPoolExecutor(
        1, 1, 0L, TimeUnit.MILLISECONDS,
        ArrayBlockingQueue(8),
        { runnable -> Thread(runnable, "MotoRadioAnalytics").apply { isDaemon = true } },
        ThreadPoolExecutor.DiscardOldestPolicy()
    )

    // A resolver that ignores interruption must not create an unbounded thread backlog.
    // One stuck daemon worker is the maximum cost; subsequent searches use the JSON fallback.
    private val dnsExecutor = ThreadPoolExecutor(
        1, 1, 0L, TimeUnit.MILLISECONDS,
        ArrayBlockingQueue(1),
        { runnable -> Thread(runnable, "MotoRadioDns").apply { isDaemon = true } },
        ThreadPoolExecutor.AbortPolicy()
    )

    private const val PREFS = "moto_radio_browser"
    private const val KEY_SERVERS = "servers"
    private const val KEY_SERVERS_TIME = "servers_time"
    private const val KEY_FAVORITES = "favorites"
    private const val SERVER_CACHE_MS = 6 * 60 * 60 * 1_000L
    private const val FALLBACK_SERVER_CACHE_MS = 15 * 60 * 1_000L
    private const val ROUND_ROBIN_SERVER = "https://all.api.radio-browser.info"
    private const val SEARCH_CACHE_MS = 7 * 24 * 60 * 60 * 1_000L
    private const val MAX_RESPONSE_BYTES = 4 * 1024 * 1024
    private const val MAX_MIRROR_ATTEMPTS = 2
    private const val MAX_CACHED_SEARCHES = 40
    private const val USER_AGENT = "MotoHeadUnit/0.2 (Android; github.com/andreasneu17/moto-headunit)"
    private const val MAX_STATION_UUID_LENGTH = 64
    private const val MAX_STATION_NAME_LENGTH = 160
    private const val MAX_COUNTRY_LENGTH = 100
    private const val MAX_COUNTRY_CODE_LENGTH = 8
    private const val MAX_LANGUAGE_LENGTH = 128
    private const val MAX_TAGS_LENGTH = 512
    private const val MAX_CODEC_LENGTH = 32
    private const val MAX_SEARCH_NAME_LENGTH = 160
    private const val MAX_SEARCH_LANGUAGE_LENGTH = 128
    private const val MAX_SEARCH_TAG_LENGTH = 128
    private const val MAX_BITRATE = 1_000
    private const val DNS_LOOKUP_TIMEOUT_MS = 2_000L

    data class Search(
        val name: String = "",
        val countryCode: String = "",
        val language: String = "",
        val tag: String = "",
        val limit: Int = 80
    ) {
        // Search fields come from cockpit text inputs and may also be supplied by future
        // callers. Keep both cache keys and encoded request URLs bounded at this boundary.
        internal fun normalizedName(): String = name.trim().take(MAX_SEARCH_NAME_LENGTH)
        internal fun normalizedCountryCode(): String =
            countryCode.trim().take(MAX_COUNTRY_CODE_LENGTH).uppercase(Locale.ROOT)
        internal fun normalizedLanguage(): String = language.trim().take(MAX_SEARCH_LANGUAGE_LENGTH)
        internal fun normalizedTag(): String = tag.trim().take(MAX_SEARCH_TAG_LENGTH)

        fun cacheKey(): String = listOf(
            normalizedName().lowercase(Locale.ROOT),
            normalizedCountryCode().lowercase(Locale.ROOT),
            normalizedLanguage().lowercase(Locale.ROOT),
            normalizedTag().lowercase(Locale.ROOT),
            limit.coerceIn(1, 200).toString()
        ).joinToString("") { "${it.length}:$it" }
    }

    data class Station(
        val uuid: String,
        val name: String,
        val streamUrl: String,
        val country: String,
        val countryCode: String,
        val language: String,
        val tags: String,
        val codec: String,
        val bitrate: Int,
        val hls: Boolean
    ) {
        fun toJson(): JSONObject = JSONObject().apply {
            put("stationuuid", uuid)
            put("name", name)
            put("url_resolved", streamUrl)
            put("country", country)
            put("countrycode", countryCode)
            put("language", language)
            put("tags", tags)
            put("codec", codec)
            put("bitrate", bitrate)
            put("hls", if (hls) 1 else 0)
        }

        companion object {
            fun fromJson(json: JSONObject): Station? {
                val uuid = json.optString("stationuuid").trim()
                val name = json.optString("name").trim()
                val url = json.optString("url_resolved").ifBlank { json.optString("url") }.trim()
                // URI schemes are case-insensitive; do not reject valid HTTP(S) URLs
                // merely because a provider returns an uppercase or mixed-case scheme.
                // Bound provider-controlled metadata before it reaches the cockpit's TextViews.
                if (uuid.isBlank() || uuid.length > MAX_STATION_UUID_LENGTH ||
                    name.isBlank() || !RadioBrowserStreamPolicy.isHttpUrl(url)
                ) return null
                return Station(
                    uuid = uuid,
                    name = name.take(MAX_STATION_NAME_LENGTH),
                    streamUrl = url,
                    country = json.optString("country").take(MAX_COUNTRY_LENGTH),
                    countryCode = json.optString("countrycode").take(MAX_COUNTRY_CODE_LENGTH),
                    language = json.optString("language").take(MAX_LANGUAGE_LENGTH),
                    tags = json.optString("tags").take(MAX_TAGS_LENGTH),
                    codec = json.optString("codec").take(MAX_CODEC_LENGTH),
                    bitrate = json.optInt("bitrate", 0).coerceIn(0, MAX_BITRATE),
                    hls = json.optInt("hls", 0) == 1
                )
            }
        }
    }

    data class SearchResult(
        val stations: List<Station>,
        val fromCache: Boolean,
        val server: String?,
        val error: String? = null
    )

    fun search(context: Context, search: Search): SearchResult {
        val cancellation = RadioBrowserSearchCancellation()
        synchronized(searchLock) {
            activeSearchCancellation?.cancel()
            activeSearchCancellation = cancellation
        }
        return try {
            search(context, search, cancellation)
        } catch (_: java.io.InterruptedIOException) {
            SearchResult(emptyList(), false, null, "Radio Browser search cancelled")
        } finally {
            synchronized(searchLock) {
                if (activeSearchCancellation === cancellation) {
                    activeSearchCancellation = null
                }
            }
        }
    }

    fun cancelCurrentSearch() {
        synchronized(searchLock) {
            activeSearchCancellation?.cancel()
            activeSearchCancellation = null
        }
    }

    private fun search(
        context: Context,
        search: Search,
        cancellation: RadioBrowserSearchCancellation
    ): SearchResult {
        cancellation.throwIfCancelled()
        val key = search.cacheKey()
        val queryBuilder = Uri.Builder()
        search.normalizedName().takeIf { it.isNotBlank() }?.let {
            queryBuilder.appendQueryParameter("name", it)
        }
        search.normalizedCountryCode().takeIf { it.isNotBlank() }?.let {
            queryBuilder.appendQueryParameter("countrycode", it)
        }
        search.normalizedLanguage().takeIf { it.isNotBlank() }?.let {
            queryBuilder.appendQueryParameter("language", it)
        }
        search.normalizedTag().takeIf { it.isNotBlank() }?.let {
            queryBuilder.appendQueryParameter("tag", it)
        }
        queryBuilder
            .appendQueryParameter("hidebroken", "true")
            .appendQueryParameter("order", "clickcount")
            .appendQueryParameter("reverse", "true")
            .appendQueryParameter("limit", search.limit.coerceIn(1, 200).toString())
        val query = queryBuilder.build().encodedQuery.orEmpty()

        var lastError: String? = null
        val servers = serverUrls(context, cancellation)
        val roundRobin = ROUND_ROBIN_SERVER
        val attemptServers = (servers.filterNot { it == roundRobin }.take(MAX_MIRROR_ATTEMPTS) +
            roundRobin).distinct()
        for (server in attemptServers) {
            cancellation.throwIfCancelled()
            try {
                val json = getJson("$server/json/stations/search?$query", cancellation)
                cancellation.throwIfCancelled()
                val stations = parseStations(json)
                val prefs = preferences(context)
                val cachePrefix = cacheStorageKey(key)
                prefs.edit()
                    .putString("${cachePrefix}_json", json.toString())
                    .putLong("${cachePrefix}_time", System.currentTimeMillis())
                    .apply()
                trimSearchCache(prefs)
                return SearchResult(stations, false, server)
            } catch (error: Exception) {
                // Do not turn executor shutdown/thread interruption into a mirror failure:
                // that would continue retrying and could even fall back to stale cache.
                cancellation.throwIfCancelled()
                lastError = error.message
            }
        }

        if (cancellation.isCancelled) {
            return SearchResult(emptyList(), false, null, "Radio Browser search cancelled")
        }
        val prefs = preferences(context)
        val cachePrefix = cacheStorageKey(key)
        val cachedJson = prefs.getString("${cachePrefix}_json", null)
        val cacheAge = System.currentTimeMillis() - prefs.getLong("${cachePrefix}_time", 0L)
        if (cachedJson != null && cacheAge in 0..SEARCH_CACHE_MS) {
            return try {
                SearchResult(parseStations(JSONArray(cachedJson)), true, null, lastError)
            } catch (_: Exception) {
                SearchResult(emptyList(), false, null, lastError ?: "Invalid cached station list")
            }
        }
        return SearchResult(emptyList(), false, null, lastError ?: context.getString(R.string.moto_radio_no_connection))
    }

    fun favorites(context: Context): List<Station> {
        val stored = preferences(context).getString(KEY_FAVORITES, "[]") ?: "[]"
        return try {
            parseStations(JSONArray(stored))
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun toggleFavorite(context: Context, station: Station): Boolean {
        val current = favorites(context).associateBy { it.uuid }.toMutableMap()
        val added = if (current.containsKey(station.uuid)) {
            current.remove(station.uuid)
            false
        } else {
            current[station.uuid] = station
            true
        }
        val array = JSONArray()
        current.values.sortedBy { it.name.lowercase(Locale.ROOT) }.forEach { array.put(it.toJson()) }
        preferences(context).edit().putString(KEY_FAVORITES, array.toString()).apply()
        return added
    }

    fun countClick(context: Context, station: Station) {
        // This is a best-effort analytics call required by Radio Browser; it never blocks playback.
        analyticsExecutor.execute {
            val path = "/json/url/${Uri.encode(station.uuid)}"
            for (server in serverUrls(context)) {
                try {
                    getBody("$server$path")
                    return@execute
                } catch (_: Exception) {
                    // Try the next mirror.
                }
            }
        }
    }

    private fun parseStations(array: JSONArray): List<Station> {
        val result = ArrayList<Station>(array.length())
        for (index in 0 until array.length()) {
            val json = array.optJSONObject(index) ?: continue
            Station.fromJson(json)?.let { result.add(it) }
        }
        return result
    }

    private fun serverUrls(
        context: Context,
        cancellation: RadioBrowserSearchCancellation? = null
    ): List<String> {
        cancellation?.throwIfCancelled()
        val prefs = preferences(context)
        val cached = prefs.getString(KEY_SERVERS, null)
        val cacheAge = System.currentTimeMillis() - prefs.getLong(KEY_SERVERS_TIME, 0L)
        if (!cached.isNullOrBlank() && cacheAge in 0..SERVER_CACHE_MS) {
            val list = try {
                parseServerList(cached)
            } catch (_: Exception) {
                emptyList()
            }
            val cacheLifetime = if (list == listOf(ROUND_ROBIN_SERVER)) {
                FALLBACK_SERVER_CACHE_MS
            } else {
                SERVER_CACHE_MS
            }
            if (list.isNotEmpty() && cacheAge <= cacheLifetime) return list
        }

        val discovered = linkedSetOf<String>()
        cancellation?.throwIfCancelled()
        try {
            // Android's system resolver can ignore thread interruption while DNS is pending.
            // Isolate it behind a short deadline so a stalled resolver cannot pin the radio
            // search worker or prevent the documented HTTPS mirror-list fallback.
            val lookup = dnsExecutor.submit<List<String>> {
                InetAddress.getAllByName("all.api.radio-browser.info").mapNotNull { address ->
                    val host = address.canonicalHostName
                    if (host.equals("all.api.radio-browser.info", ignoreCase = true)) null
                    else RadioBrowserServerPolicy.httpsBaseUrl(host)
                }
            }
            try {
                discovered.addAll(lookup.get(DNS_LOOKUP_TIMEOUT_MS, TimeUnit.MILLISECONDS))
            } catch (_: java.util.concurrent.TimeoutException) {
                lookup.cancel(true)
                // Remove a timed-out lookup that never left the queue; otherwise a stuck DNS
                // worker could leave a cancelled task occupying the only waiting slot.
                dnsExecutor.purge()
            } catch (interrupted: InterruptedException) {
                lookup.cancel(true)
                dnsExecutor.purge()
                Thread.currentThread().interrupt()
                throw InterruptedIOException("Radio Browser mirror discovery interrupted").apply {
                    initCause(interrupted)
                }
            } catch (_: java.util.concurrent.ExecutionException) {
                // Use the documented JSON mirror list endpoint below instead.
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            // A previous platform DNS lookup may still be stuck; use the HTTPS fallback.
        }

        if (discovered.isEmpty()) {
            cancellation?.throwIfCancelled()
            try {
                val mirrors = getJson(
                    "https://all.api.radio-browser.info/json/servers",
                    cancellation
                )
                for (i in 0 until mirrors.length()) {
                    val host = mirrors.optJSONObject(i)?.optString("name").orEmpty()
                    RadioBrowserServerPolicy.httpsBaseUrl(host)?.let(discovered::add)
                }
            } catch (_: Exception) {
                // Keep the all.api round-robin endpoint as final fallback.
            }
        }

        cancellation?.throwIfCancelled()
        discovered.add(ROUND_ROBIN_SERVER)
        val list = discovered.toMutableList()
        Collections.shuffle(list)
        val encoded = JSONArray()
        list.forEach { encoded.put(it) }
        prefs.edit()
            .putString(KEY_SERVERS, encoded.toString())
            .putLong(KEY_SERVERS_TIME, System.currentTimeMillis())
            .apply()
        return list
    }

    private fun parseServerList(raw: String): List<String> {
        val json = JSONArray(raw)
        return (0 until json.length()).mapNotNull { index ->
            RadioBrowserServerPolicy.parseBaseUrl(json.optString(index))
        }.distinct()
    }

    private fun getJson(
        address: String,
        cancellation: RadioBrowserSearchCancellation? = null
    ): JSONArray = JSONArray(getBody(address, cancellation))

    private fun getBody(
        address: String,
        cancellation: RadioBrowserSearchCancellation? = null
    ): String {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5_000
            readTimeout = 8_000
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
            instanceFollowRedirects = true
        }
        cancellation?.attach(connection)
        try {
            cancellation?.throwIfCancelled()
            val status = connection.responseCode
            if (status !in 200..299) throw IllegalStateException("Radio Browser HTTP $status")
            return connection.inputStream.use { input ->
                readBounded(input, MAX_RESPONSE_BYTES)
            }
        } finally {
            cancellation?.detach(connection)
            connection.disconnect()
        }
    }

    internal fun readBounded(input: InputStream, maximumBytes: Int): String {
        require(maximumBytes >= 0) { "maximumBytes must not be negative" }
        val output = ByteArrayOutputStream(minOf(maximumBytes, 8 * 1024))
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val remaining = maximumBytes - output.size()
            // Read at most one byte beyond the limit so oversized responses are detected
            // without materializing the full response in memory.
            val readLimit = if (remaining == Int.MAX_VALUE) buffer.size
                else minOf(buffer.size, remaining + 1)
            val count = input.read(buffer, 0, readLimit)
            if (count < 0) break
            if (count > remaining) {
                throw IllegalStateException("Radio Browser response too large")
            }
            if (count == 0) {
                // A few wrapped/custom streams may return zero for a non-empty read request.
                // Fall back to a single-byte read so the bounded loop cannot spin forever.
                val singleByte = input.read()
                if (singleByte < 0) break
                if (remaining == 0) {
                    throw IllegalStateException("Radio Browser response too large")
                }
                output.write(singleByte)
            } else {
                output.write(buffer, 0, count)
            }
        }
        return String(output.toByteArray(), Charsets.UTF_8)
    }

    private fun trimSearchCache(prefs: android.content.SharedPreferences) {
        val now = System.currentTimeMillis()
        val entries = prefs.all.keys
            .filter { it.startsWith("search_cache_") && it.endsWith("_time") }
            .mapNotNull { timeKey ->
                val prefix = timeKey.removeSuffix("_time")
                val timestamp = (prefs.all[timeKey] as? Long) ?: return@mapNotNull null
                prefix to timestamp
            }
        val remove = entries
            .filter { now - it.second > SEARCH_CACHE_MS || now < it.second }
            .map { it.first }
            .toMutableSet()
        val retained = entries.filterNot { it.first in remove }.sortedByDescending { it.second }
        retained.drop(MAX_CACHED_SEARCHES).forEach { remove.add(it.first) }
        if (remove.isNotEmpty()) {
            val editor = prefs.edit()
            remove.forEach { prefix ->
                editor.remove("${prefix}_json")
                editor.remove("${prefix}_time")
            }
            editor.apply()
        }
    }

    private fun cacheStorageKey(key: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray(Charsets.UTF_8))
        val suffix = digest.joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
        return "search_cache_$suffix"
    }

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
