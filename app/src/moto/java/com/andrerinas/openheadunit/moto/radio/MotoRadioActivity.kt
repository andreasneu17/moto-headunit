package com.andrerinas.openheadunit.moto.radio

import com.andrerinas.openheadunit.moto.theme.MotoSkinPalette

import android.content.ComponentName
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.andrerinas.openheadunit.R
import com.andrerinas.openheadunit.moto.media.MotoMediaPlaybackService
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.Locale

/** Radio Browser station discovery and playback using the shared Moto Media3 session. */
class MotoRadioActivity : AppCompatActivity() {
    private val skin by lazy { MotoSkinPalette.load(this) }
    private val BACKGROUND: Int get() = skin.background
    private val PANEL: Int get() = skin.panel
    private val BORDER: Int get() = skin.border
    private val MUTED: Int get() = skin.muted


    private lateinit var queryInput: EditText
    private lateinit var statusText: TextView
    private lateinit var nowPlayingText: TextView
    private lateinit var stationList: LinearLayout
    private lateinit var favoritesButton: TextView

    private var stations: List<RadioBrowserClient.Station> = emptyList()
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var connecting = false
    private var showingFavorites = false
    private var filterCountryCode = ""
    private var filterLanguage = ""
    private var filterTag = ""
    private var pendingStation: RadioBrowserClient.Station? = null
    private var pendingClickStation: RadioBrowserClient.Station? = null
    private var queuedStations: Map<String, RadioBrowserClient.Station> = emptyMap()
    private var stationLoadGeneration = 0L
    private var stationLoadInProgress = false
    private val refreshHandler = Handler(Looper.getMainLooper())
    private val autoRefresh = object : Runnable {
        override fun run() {
            if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) &&
                !showingFavorites && !stationLoadInProgress
            ) {
                // A slow mobile connection must be allowed to finish the current request.
                // Starting another refresh would cancel it through RadioBrowserClient's
                // single-active-search policy and could prevent results from ever arriving.
                showAllStations()
            }
            refreshHandler.postDelayed(this, AUTO_REFRESH_INTERVAL_MS)
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val stationId = mediaItem?.mediaId?.removePrefix("radiobrowser:")
            pendingClickStation = stationId?.let { queuedStations[it] }
            updateNowPlaying()
        }

        override fun onEvents(player: Player, events: Player.Events) {
            updateNowPlaying()
            if (player.playbackState == Player.STATE_READY) {
                pendingClickStation?.let { station ->
                    pendingClickStation = null
                    RadioBrowserClient.countClick(this@MotoRadioActivity, station)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = BACKGROUND
        window.navigationBarColor = BACKGROUND
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        setContentView(buildUi())
        if (savedInstanceState != null) {
            queryInput.setText(savedInstanceState.getString(STATE_QUERY, ""))
            filterCountryCode = savedInstanceState.getString(STATE_COUNTRY, "").orEmpty()
            filterLanguage = savedInstanceState.getString(STATE_LANGUAGE, "").orEmpty()
            filterTag = savedInstanceState.getString(STATE_TAG, "").orEmpty()
            showingFavorites = savedInstanceState.getBoolean(STATE_FAVORITES, false)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(STATE_QUERY, queryInput.text?.toString().orEmpty())
        outState.putString(STATE_COUNTRY, filterCountryCode)
        outState.putString(STATE_LANGUAGE, filterLanguage)
        outState.putString(STATE_TAG, filterTag)
        outState.putBoolean(STATE_FAVORITES, showingFavorites)
        super.onSaveInstanceState(outState)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 &&
            currentFocus !== queryInput
        ) {
            val player = controller
            if (player != null && player.mediaItemCount > 0) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        player.seekToPreviousMediaItem()
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        player.seekToNextMediaItem()
                        return true
                    }
                }
            }
        }
        // UP/DOWN and CENTER keep standard focus traversal and station-row activation.
        return super.dispatchKeyEvent(event)
    }

    override fun onStart() {
        super.onStart()
        connectController()
        if (showingFavorites) {
            showFavorites()
        } else if (!stationLoadInProgress) {
            // Refresh whenever the radio screen becomes visible again, but let an in-flight
            // request finish if the Activity was only temporarily covered.
            showAllStations()
        }
        refreshHandler.removeCallbacks(autoRefresh)
        refreshHandler.postDelayed(autoRefresh, AUTO_REFRESH_INTERVAL_MS)
    }

    override fun onStop() {
        // A configuration change creates a replacement Activity. Cancel the old screen's
        // network request so it cannot occupy the shared search worker ahead of the new one.
        if (isFinishing || isChangingConfigurations) {
            // Invalidate the old Activity's callback before cancellation: an HTTP task may
            // already have completed and queued its main-thread delivery.
            stationLoadGeneration++
            stationLoadInProgress = false
            RadioBrowserClient.cancelCurrentSearch()
            stationSearchExecutor.queue.clear()
        }
        refreshHandler.removeCallbacks(autoRefresh)
        controller?.removeListener(playerListener)
        controller = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        connecting = false
        super.onStop()
    }

    private fun connectController() {
        if (connecting || controller != null) return
        connecting = true
        val token = SessionToken(this, ComponentName(this, MotoMediaPlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        controllerFuture = future
        future.addListener({
            // onStop() releases and clears this future. A callback from that older connection
            // must not take ownership after the Activity has already started a newer request.
            if (controllerFuture !== future) return@addListener
            connecting = false
            try {
                val connected = future.get()
                if (isFinishing || isDestroyed ||
                    !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
                ) {
                    MediaController.releaseFuture(future)
                    return@addListener
                }
                controller = connected
                connected.addListener(playerListener)
                pendingStation?.let { station ->
                    pendingStation = null
                    playStation(station)
                }
                updateNowPlaying()
            } catch (_: ExecutionException) {
                MediaController.releaseFuture(future)
                if (controllerFuture === future) controllerFuture = null
                statusText.text = getString(R.string.moto_radio_player_error)
            } catch (_: Exception) {
                MediaController.releaseFuture(future)
                if (controllerFuture === future) controllerFuture = null
                statusText.text = getString(R.string.moto_radio_connection_error)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun buildUi(): View =
        if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            buildLandscapeUi()
        } else {
            buildPortraitUi()
        }

    private fun buildLandscapeUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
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
        header.addView(text(getString(R.string.moto_radio_title), 19f, skin.text, true),
            weightParams(1f))
        header.addView(button(getString(R.string.moto_radio_back)) { finish() },
            LinearLayout.LayoutParams(dp(104), dp(64)))
        left.addView(header, LinearLayout.LayoutParams(-1, dp(68)))
        addSearchControls(left, landscape = true)
        addNowPlaying(left)
        val leftScroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(left, android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        root.addView(leftScroll, weightParams(1f, end = dp(8)))

        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        right.addView(text(getString(R.string.moto_radio_stations), 14f, MUTED, true),
            LinearLayout.LayoutParams(-1, dp(32)))
        addStationList(right)
        root.addView(right, weightParams(1.15f, start = dp(8)))
        return root
    }

    private fun buildPortraitUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setBackgroundColor(BACKGROUND)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(text(getString(R.string.moto_radio_title), 21f, skin.text, true),
            weightParams(1f))
        header.addView(button(getString(R.string.moto_radio_back)) { finish() },
            LinearLayout.LayoutParams(dp(112), dp(64)))
        root.addView(header, LinearLayout.LayoutParams(-1, dp(68)))
        addSearchControls(root, landscape = false)
        addNowPlaying(root)
        root.addView(text(getString(R.string.moto_radio_stations), 14f, MUTED, true),
            LinearLayout.LayoutParams(-1, dp(32)))
        addStationList(root)
        return root
    }

    private fun addSearchControls(parent: LinearLayout, landscape: Boolean) {
        queryInput = EditText(this).apply {
            setSingleLine(true)
            textSize = 16f
            setTextColor(skin.text)
            setHintTextColor(MUTED)
            hint = getString(R.string.moto_radio_search_hint)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            background = panelBackground()
            setPadding(dp(12), 0, dp(12), 0)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    showAllStations()
                    true
                } else false
            }
        }
        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        searchRow.addView(queryInput, weightParams(1f, end = dp(5)))
        searchRow.addView(button(getString(R.string.moto_radio_search), primary = true) {
            showAllStations()
        }, LinearLayout.LayoutParams(if (landscape) dp(112) else dp(126), dp(64)))
        parent.addView(searchRow, LinearLayout.LayoutParams(-1, dp(68)).apply {
            topMargin = dp(4)
            bottomMargin = dp(6)
        })

        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        modeRow.addView(button(getString(R.string.moto_radio_top)) {
            queryInput.setText("")
            showingFavorites = false
            loadStations("")
        }, weightParams(1f, end = dp(4)))
        favoritesButton = button(getString(R.string.moto_radio_favorites)) {
            showFavorites()
        }
        modeRow.addView(favoritesButton, weightParams(1f, start = dp(4)))
        modeRow.addView(button(getString(R.string.moto_radio_filter)) {
            showFilterDialog()
        }, LinearLayout.LayoutParams(dp(88), dp(64)).apply { marginStart = dp(4) })
        parent.addView(modeRow, LinearLayout.LayoutParams(-1, dp(64)).apply {
            bottomMargin = dp(8)
        })
    }

    private fun addNowPlaying(parent: LinearLayout) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = panelBackground()
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }
        nowPlayingText = text(getString(R.string.moto_radio_not_playing), 15f, skin.text, true)
        panel.addView(nowPlayingText, LinearLayout.LayoutParams(-1, dp(38)))
        statusText = text(getString(R.string.moto_radio_loading), 12f, MUTED)
        panel.addView(statusText, LinearLayout.LayoutParams(-1, dp(30)))
        parent.addView(panel, LinearLayout.LayoutParams(-1, dp(78)).apply {
            bottomMargin = dp(8)
        })
    }

    private fun addStationList(parent: LinearLayout) {
        val scroll = ScrollView(this).apply {
            isFillViewport = false
            clipToPadding = false
        }
        stationList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(stationList)
        parent.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    private fun showAllStations() {
        showingFavorites = false
        loadStations(queryInput.text?.toString().orEmpty())
    }

    private fun loadStations(query: String) {
        val requestGeneration = ++stationLoadGeneration
        val normalizedQuery = query.trim()
        val countryCode = filterCountryCode
        val language = filterLanguage
        val tag = filterTag
        stationLoadInProgress = true
        statusText.text = getString(R.string.moto_radio_loading)
        // Keep rapid taps/filter changes from creating an unbounded number of search threads.
        // Cancel the active HTTP request and retain only the newest queued query.
        RadioBrowserClient.cancelCurrentSearch()
        stationSearchExecutor.execute {
            val result = try {
                RadioBrowserClient.search(
                this,
                RadioBrowserClient.Search(
                    name = normalizedQuery,
                    countryCode = countryCode,
                    language = language,
                    tag = tag
                )
                )
            } catch (_: Exception) {
                RadioBrowserClient.SearchResult(
                    emptyList(),
                    false,
                    null,
                    getString(R.string.moto_radio_no_connection)
                )
            }
            runOnUiThread {
                // A configuration change can destroy this Activity without setting isFinishing.
                // Drop late callbacks before touching the old view tree or request state.
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (requestGeneration != stationLoadGeneration) return@runOnUiThread
                stationLoadInProgress = false
                stations = result.stations
                renderStations()
                statusText.text = when {
                    result.stations.isEmpty() -> result.error ?: getString(R.string.moto_radio_empty)
                    result.fromCache -> getString(R.string.moto_radio_offline_cache, result.stations.size)
                    else -> getString(R.string.moto_radio_results, result.stations.size)
                }
            }
        }
    }

    private fun showFilterDialog() {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val country = EditText(this).apply {
            setSingleLine(true)
            textSize = 15f
            hint = getString(R.string.moto_radio_country_code_hint)
            setText(filterCountryCode)
        }
        val language = EditText(this).apply {
            setSingleLine(true)
            textSize = 15f
            hint = getString(R.string.moto_radio_language_hint)
            setText(filterLanguage)
        }
        val tag = EditText(this).apply {
            setSingleLine(true)
            textSize = 15f
            hint = getString(R.string.moto_radio_tag_hint)
            setText(filterTag)
        }
        form.addView(country, LinearLayout.LayoutParams(-1, dp(58)))
        form.addView(language, LinearLayout.LayoutParams(-1, dp(58)))
        form.addView(tag, LinearLayout.LayoutParams(-1, dp(58)))

        AlertDialog.Builder(this)
            .setTitle(R.string.moto_radio_filter_title)
            .setView(form)
            .setNegativeButton(android.R.string.cancel, null)
            .setNeutralButton(R.string.moto_radio_clear_filter) { _, _ ->
                filterCountryCode = ""
                filterLanguage = ""
                filterTag = ""
                showAllStations()
            }
            .setPositiveButton(R.string.moto_radio_apply_filter) { _, _ ->
                filterCountryCode = country.text?.toString()?.trim()?.uppercase(Locale.ROOT).orEmpty()
                filterLanguage = language.text?.toString()?.trim().orEmpty()
                filterTag = tag.text?.toString()?.trim().orEmpty()
                showAllStations()
            }
            .show()
    }

    private fun showFavorites() {
        stationLoadGeneration++ // Invalidate any search that is still returning in the background.
        stationLoadInProgress = false
        RadioBrowserClient.cancelCurrentSearch()
        stationSearchExecutor.queue.clear()
        showingFavorites = true
        stations = RadioBrowserClient.favorites(this)
        renderStations()
        statusText.text = getString(R.string.moto_radio_favorites_count, stations.size)
    }

    private fun renderStations() {
        stationList.removeAllViews()
        if (stations.isEmpty()) {
            stationList.addView(text(getString(R.string.moto_radio_empty), 14f, MUTED),
                LinearLayout.LayoutParams(-1, dp(64)))
            return
        }
        val favoriteIds = RadioBrowserClient.favorites(this).map { it.uuid }.toSet()
        stations.forEach { station ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val details = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                background = panelBackground()
                setPadding(dp(10), dp(4), dp(8), dp(4))
                isClickable = true
                isFocusable = true
                setOnClickListener { playStation(station) }
            }
            details.addView(text(station.name, 14f, skin.text, true),
                LinearLayout.LayoutParams(-1, dp(28)))
            val metadata = listOf(station.country, station.codec, if (station.bitrate > 0) "${station.bitrate} kbps" else "")
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            details.addView(text(metadata, 11f, MUTED),
                LinearLayout.LayoutParams(-1, dp(24)))
            row.addView(details, weightParams(1f, end = dp(4)))
            row.addView(button(if (station.uuid in favoriteIds) "★" else "☆") {
                RadioBrowserClient.toggleFavorite(this, station)
                if (showingFavorites) showFavorites() else renderStations()
            }, LinearLayout.LayoutParams(dp(64), dp(64)).apply { marginEnd = dp(4) })
            row.addView(button(getString(R.string.moto_radio_play), primary = true) {
                playStation(station)
            }, LinearLayout.LayoutParams(dp(84), dp(64)))
            stationList.addView(row, LinearLayout.LayoutParams(-1, dp(68)).apply {
                bottomMargin = dp(4)
            })
        }
    }

    private fun playStation(station: RadioBrowserClient.Station) {
        val player = controller
        if (player == null) {
            pendingStation = station
            statusText.text = getString(R.string.moto_radio_connecting)
            connectController()
            return
        }

        if (station.streamUrl.startsWith("http://", ignoreCase = true)) {
            AlertDialog.Builder(this)
                .setTitle(R.string.moto_radio_unencrypted_title)
                .setMessage(R.string.moto_radio_unencrypted_message)
                .setNegativeButton(R.string.moto_radio_cancel, null)
                .setPositiveButton(R.string.moto_radio_play_anyway) { _, _ ->
                    startStationPlayback(player, station)
                }
                .show()
        } else {
            startStationPlayback(player, station)
        }
    }

    private fun toMediaItem(station: RadioBrowserClient.Station): MediaItem {
        val itemBuilder = MediaItem.Builder()
            .setMediaId("radiobrowser:${station.uuid}")
            .setUri(station.streamUrl)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(station.name)
                    .setArtist(listOf(station.country, station.language)
                        .filter { it.isNotBlank() }.joinToString(" · "))
                    .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
                    .build()
            )
        if (station.hls || station.streamUrl.contains(".m3u8", ignoreCase = true)) {
            itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        return itemBuilder.build()
    }

    private fun startStationPlayback(
        player: MediaController,
        station: RadioBrowserClient.Station
    ) {
        // Keep HTTP stations out of the automatic next/previous queue: each cleartext URL must
        // get its own explicit confirmation before playback. Secure HTTPS stations form a queue.
        val secureQueue = stations.filter {
            it.streamUrl.startsWith("https://", ignoreCase = true)
        }
        val queueStations = if (station.streamUrl.startsWith("https://", ignoreCase = true) &&
            secureQueue.any { it.uuid == station.uuid }
        ) {
            secureQueue
        } else {
            listOf(station)
        }
        val selectedIndex = queueStations.indexOfFirst { it.uuid == station.uuid }.coerceAtLeast(0)
        queuedStations = queueStations.associateBy { it.uuid }
        pendingClickStation = station
        // Radio stations are played in deterministic order; do not inherit a local-music shuffle
        // or repeat-one setting from the shared MediaSession.
        player.shuffleModeEnabled = false
        player.repeatMode = Player.REPEAT_MODE_OFF
        val queue = queueStations.map(::toMediaItem)
        player.setMediaItems(queue, selectedIndex, 0L)
        player.prepare()
        player.play()
        nowPlayingText.text = station.name
        statusText.text = getString(R.string.moto_radio_playing)
    }

    private fun updateNowPlaying() {
        val title = controller?.currentMediaItem?.mediaMetadata?.title?.toString()
            ?.takeIf { it.isNotBlank() }
        nowPlayingText.text = title ?: getString(R.string.moto_radio_not_playing)
    }

    private fun button(label: String, primary: Boolean = false, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(if (primary) skin.accentText else skin.text)
            minHeight = dp(64)
            isClickable = true
            isFocusable = true
            background = skin.controlBackground(
                this@MotoRadioActivity,
                fillColor = if (primary) skin.accent else PANEL,
                cornerRadiusDp = 14f
            )
            contentDescription = label
            setOnClickListener { action() }
        }

    private fun text(label: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = label
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun panelBackground() = GradientDrawable().apply {
        setColor(PANEL)
        cornerRadius = dp(14).toFloat()
        setStroke(dp(1), BORDER)
    }

    private fun weightParams(weight: Float, start: Int = 0, end: Int = 0) =
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, weight).apply {
            marginStart = start
            marginEnd = end
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private val stationSearchExecutor = ThreadPoolExecutor(
            1,
            1,
            0L,
            TimeUnit.MILLISECONDS,
            ArrayBlockingQueue(1),
            { task -> Thread(task, "MotoRadioSearch").apply { isDaemon = true } },
            ThreadPoolExecutor.DiscardOldestPolicy()
        )

        private const val AUTO_REFRESH_INTERVAL_MS = 30 * 60 * 1_000L
        private const val STATE_QUERY = "moto_radio_query"
        private const val STATE_COUNTRY = "moto_radio_country"
        private const val STATE_LANGUAGE = "moto_radio_language"
        private const val STATE_TAG = "moto_radio_tag"
        private const val STATE_FAVORITES = "moto_radio_favorites"
    }
}
