package com.andrerinas.openheadunit.moto.media

import com.andrerinas.openheadunit.moto.theme.MotoSkinPalette

import android.content.ComponentName
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.andrerinas.openheadunit.R
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ExecutionException
import java.util.concurrent.Future
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Full-screen, glove-friendly control surface for the Moto local music player. */
class MotoMediaPlayerActivity : AppCompatActivity() {
    private val skin by lazy { MotoSkinPalette.load(this) }
    private val BACKGROUND: Int get() = skin.background
    private val PANEL: Int get() = skin.panel
    private val BORDER: Int get() = skin.border
    private val MUTED: Int get() = skin.muted


    private lateinit var statusText: TextView
    private lateinit var titleText: TextView
    private lateinit var subtitleText: TextView
    private lateinit var playPauseButton: TextView
    private lateinit var shuffleButton: TextView
    private lateinit var repeatButton: TextView
    private lateinit var trackList: LinearLayout

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var tracks: List<MediaItem> = emptyList()
    private var connecting = false
    private var replaceQueueOnConnect = false
    private var pendingTrackMediaId: String? = null
    private var clearEmptyQueueOnConnect = false
    private var scanGeneration = 0L
    private var scanFuture: Future<*>? = null
    private val scanExecutor = ThreadPoolExecutor(
        1,
        1,
        0L,
        TimeUnit.MILLISECONDS,
        ArrayBlockingQueue(1),
        { task -> Thread(task, "MotoMusicLibraryScan").apply { isDaemon = true } },
        ThreadPoolExecutor.DiscardOldestPolicy()
    )

    private val treePicker =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
            if (uri != null) {
                if (MotoMusicLibrary.saveSelectedTree(this, uri)) {
                    // A selection queued before this folder switch belongs to the old library.
                    // Do not let a still-pending MediaController connection start that old track.
                    pendingTrackMediaId = null
                    statusText.text = getString(R.string.moto_player_folder_loading)
                    replaceQueueOnConnect = true
                    clearEmptyQueueOnConnect = false
                    scanSelectedFolder(replaceQueue = true)
                } else {
                    statusText.text = getString(R.string.moto_player_folder_access_error)
                }
            }
        }

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            updatePlaybackState()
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
        pendingTrackMediaId = savedInstanceState?.getString(STATE_PENDING_TRACK_MEDIA_ID)
        showSavedFolderState()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        pendingTrackMediaId?.let { outState.putString(STATE_PENDING_TRACK_MEDIA_ID, it) }
        super.onSaveInstanceState(outState)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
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
        // DPAD_UP/DOWN and CENTER retain Android's normal focus navigation and button activation.
        return super.dispatchKeyEvent(event)
    }

    override fun onStart() {
        super.onStart()
        connectController()
    }

    override fun onStop() {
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
        val token = SessionToken(
            this,
            ComponentName(this, MotoMediaPlaybackService::class.java)
        )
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
                val requestedTrackMediaId = pendingTrackMediaId
                val requestedTrackIndex = requestedTrackMediaId?.let { mediaId ->
                    tracks.indexOfFirst { it.mediaId == mediaId }
                } ?: -1
                if (requestedTrackIndex >= 0) {
                    pendingTrackMediaId = null
                    connected.setMediaItems(tracks, requestedTrackIndex, 0L)
                    connected.prepare()
                    connected.play()
                    replaceQueueOnConnect = false
                    clearEmptyQueueOnConnect = false
                } else if (requestedTrackMediaId != null && tracks.isEmpty() &&
                    MotoMusicLibrary.selectedTreeUri(this) != null
                ) {
                    // A restored Activity may reconnect before its folder scan starts or
                    // finishes. Start it if needed and keep the stable media ID until resolved.
                    if (scanFuture?.isDone != false) scanSelectedFolder()
                } else {
                    if (requestedTrackMediaId != null) {
                        // The selected folder may have changed while the MediaSession connected.
                        // Never reinterpret an old list index as a different track in the new scan.
                        pendingTrackMediaId = null
                    }
                    if (clearEmptyQueueOnConnect) {
                        connected.clearMediaItems()
                        clearEmptyQueueOnConnect = false
                    } else if (tracks.isNotEmpty() &&
                        (connected.mediaItemCount == 0 || replaceQueueOnConnect)
                    ) {
                        connected.setMediaItems(tracks)
                        connected.prepare()
                        replaceQueueOnConnect = false
                    } else if (
                        tracks.isEmpty() &&
                        MotoMusicLibrary.selectedTreeUri(this) != null &&
                        scanFuture?.isDone != false
                    ) {
                        scanSelectedFolder()
                    }
                }
                updatePlaybackState()
            } catch (_: ExecutionException) {
                MediaController.releaseFuture(future)
                if (controllerFuture === future) controllerFuture = null
                statusText.text = getString(R.string.moto_player_service_error)
            } catch (_: Exception) {
                MediaController.releaseFuture(future)
                if (controllerFuture === future) controllerFuture = null
                statusText.text = getString(R.string.moto_player_connection_error)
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
        header.addView(text(getString(R.string.moto_player_title), 19f, skin.text, true), weightParams(1f))
        header.addView(button(getString(R.string.moto_player_radio)) {
            startActivity(Intent(this, com.andrerinas.openheadunit.moto.radio.MotoRadioActivity::class.java))
        }, LinearLayout.LayoutParams(dp(104), dp(64)).apply { marginEnd = dp(4) })
        header.addView(button(getString(R.string.moto_player_back)) { finish() }, LinearLayout.LayoutParams(dp(104), dp(64)))
        left.addView(header, LinearLayout.LayoutParams(-1, dp(68)))

        addNowPlayingPanel(left, heightDp = 104)
        addTransportControls(left, heightDp = 76)
        addPlaybackModeControls(left)
        val leftScroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(left, android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        root.addView(leftScroll, weightParams(1f, end = dp(8)))

        val right = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        statusText = text(getString(R.string.moto_player_folder_prompt), 13f, MUTED)
        statusText.gravity = Gravity.CENTER_VERTICAL
        right.addView(statusText, LinearLayout.LayoutParams(-1, dp(40)))
        right.addView(button(getString(R.string.moto_player_select_folder)) {
            treePicker.launch(MotoMusicLibrary.selectedTreeUri(this))
        }, LinearLayout.LayoutParams(-1, dp(64)).apply { bottomMargin = dp(8) })
        right.addView(text(getString(R.string.moto_player_track_list), 14f, MUTED, true), LinearLayout.LayoutParams(-1, dp(30)))
        addTrackList(right)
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
        header.addView(text(getString(R.string.moto_player_title), 21f, skin.text, true), weightParams(1f))
        header.addView(button(getString(R.string.moto_player_radio)) {
            startActivity(Intent(this, com.andrerinas.openheadunit.moto.radio.MotoRadioActivity::class.java))
        }, LinearLayout.LayoutParams(dp(112), dp(64)).apply { marginEnd = dp(4) })
        header.addView(button(getString(R.string.moto_player_back)) { finish() }, LinearLayout.LayoutParams(dp(112), dp(64)))
        root.addView(header, LinearLayout.LayoutParams(-1, dp(68)))

        statusText = text(getString(R.string.moto_player_folder_prompt), 14f, MUTED)
        statusText.gravity = Gravity.CENTER_VERTICAL
        root.addView(statusText, LinearLayout.LayoutParams(-1, dp(48)))

        root.addView(button(getString(R.string.moto_player_select_folder)) {
            treePicker.launch(MotoMusicLibrary.selectedTreeUri(this))
        }, LinearLayout.LayoutParams(-1, dp(72)).apply {
            topMargin = dp(6)
            bottomMargin = dp(10)
        })

        addNowPlayingPanel(root, heightDp = 94)
        addTransportControls(root, heightDp = 76)
        addPlaybackModeControls(root)
        root.addView(text(getString(R.string.moto_player_track_list), 14f, MUTED, true), LinearLayout.LayoutParams(-1, dp(32)))
        addTrackList(root)
        return root
    }

    private fun addNowPlayingPanel(parent: LinearLayout, heightDp: Int) {
        val nowPlaying = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = panelBackground()
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        titleText = text(getString(R.string.moto_player_no_title), 20f, skin.text, true)
        subtitleText = text(getString(R.string.moto_player_choose_track), 14f, MUTED)
        nowPlaying.addView(titleText, LinearLayout.LayoutParams(-1, dp(38)))
        nowPlaying.addView(subtitleText, LinearLayout.LayoutParams(-1, dp(32)))
        parent.addView(nowPlaying, LinearLayout.LayoutParams(-1, dp(heightDp)).apply {
            topMargin = dp(6)
            bottomMargin = dp(8)
        })
    }

    private fun addTransportControls(parent: LinearLayout, heightDp: Int) {
        val transport = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        transport.addView(button(getString(R.string.moto_player_previous)) { controller?.seekToPreviousMediaItem() },
            weightParams(1f, end = dp(4)))
        playPauseButton = button(getString(R.string.moto_player_play), primary = true) { togglePlayback() }
        transport.addView(playPauseButton, weightParams(1.1f, start = dp(4), end = dp(4)))
        transport.addView(button(getString(R.string.moto_player_next)) { controller?.seekToNextMediaItem() },
            weightParams(1f, start = dp(4)))
        parent.addView(transport, LinearLayout.LayoutParams(-1, dp(heightDp)))
    }

    private fun addPlaybackModeControls(parent: LinearLayout) {
        val modes = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        shuffleButton = button(getString(R.string.moto_player_shuffle_off)) {
            val player = controller ?: return@button
            player.shuffleModeEnabled = !player.shuffleModeEnabled
            updatePlaybackState()
        }
        repeatButton = button(getString(R.string.moto_player_repeat_off)) {
            val player = controller ?: return@button
            player.repeatMode = when (player.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
            updatePlaybackState()
        }
        modes.addView(shuffleButton, weightParams(1f, end = dp(4)))
        modes.addView(repeatButton, weightParams(1f, start = dp(4)))
        parent.addView(modes, LinearLayout.LayoutParams(-1, dp(64)).apply {
            topMargin = dp(6)
            bottomMargin = dp(6)
        })
    }

    private fun addTrackList(parent: LinearLayout) {
        val scroll = ScrollView(this).apply {
            isFillViewport = false
            clipToPadding = false
        }
        trackList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(trackList)
        parent.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    private fun showSavedFolderState() {
        statusText.text = if (MotoMusicLibrary.selectedTreeUri(this) == null) {
            getString(R.string.moto_player_folder_prompt)
        } else {
            getString(R.string.moto_player_folder_loading)
        }
    }

    private fun scanSelectedFolder(replaceQueue: Boolean = false) {
        val requestGeneration = ++scanGeneration
        // Metadata providers can occasionally ignore interruption. Keep at most one active
        // scan thread and one newest pending request instead of spawning a thread per tap.
        scanFuture?.cancel(true)
        scanExecutor.queue.clear()
        clearEmptyQueueOnConnect = false // A newer scan supersedes a pending empty-folder result.
        statusText.text = getString(R.string.moto_player_folder_searching)

        val future = scanExecutor.submit {
            val result = try {
                MotoMusicLibrary.scan(this)
            } catch (_: InterruptedException) {
                return@submit
            } catch (_: SecurityException) {
                MotoMusicLibrary.ScanResult(
                    emptyList(),
                    null,
                    getString(R.string.moto_player_folder_permission_revoked)
                )
            } catch (_: Exception) {
                MotoMusicLibrary.ScanResult(
                    emptyList(),
                    null,
                    getString(R.string.moto_player_folder_read_error)
                )
            }
            runOnUiThread {
                if (requestGeneration == scanGeneration) scanFuture = null
                if (isFinishing || isDestroyed ||
                    requestGeneration != scanGeneration
                ) return@runOnUiThread
                tracks = result.tracks
                trackList.removeAllViews()
                if (tracks.isEmpty()) {
                    // A successful empty scan proves the requested track is no longer present.
                    // Keep the pending ID after provider/permission errors so a later retry can
                    // still resolve the rider's selection.
                    if (result.error == null) pendingTrackMediaId = null
                    // A valid but empty new folder is an intentional new library selection.
                    // Clear the previous queue only after the scan succeeded; a permission or
                    // provider error must not destroy music that is already queued/playing.
                    if (result.error == null && (replaceQueue || replaceQueueOnConnect)) {
                        val activePlayer = controller
                        if (activePlayer != null) {
                            activePlayer.clearMediaItems()
                        } else {
                            clearEmptyQueueOnConnect = true
                        }
                        replaceQueueOnConnect = false
                    }
                    statusText.text = result.error ?: getString(R.string.moto_player_no_tracks)
                    return@runOnUiThread
                }
                statusText.text = getString(R.string.moto_player_folder_selected, tracks.size, result.folderName ?: "")
                tracks.forEachIndexed { index, item ->
                    val title = item.mediaMetadata.title?.toString()
                        ?: getString(R.string.moto_player_no_title)
                    val artist = item.mediaMetadata.artist?.toString()?.takeIf { it.isNotBlank() }
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(14), dp(4), dp(14), dp(4))
                        background = panelBackground()
                        isClickable = true
                        isFocusable = true
                        contentDescription = listOfNotNull(title, artist).joinToString(" · ")
                        setOnClickListener { playTrack(index) }
                        addView(text(
                            getString(R.string.moto_player_track_row, index + 1, title),
                            15f,
                            skin.text,
                            true
                        ), LinearLayout.LayoutParams(-1, dp(30)))
                        artist?.let {
                            addView(text(it, 12f, MUTED), LinearLayout.LayoutParams(-1, dp(22)))
                        }
                    }
                    trackList.addView(row, LinearLayout.LayoutParams(-1, dp(64)).apply {
                        bottomMargin = dp(4)
                    })
                }
                val activePlayer = controller
                val requestedTrackIndex = pendingTrackMediaId?.let { mediaId ->
                    tracks.indexOfFirst { it.mediaId == mediaId }
                } ?: -1
                if (requestedTrackIndex >= 0 && activePlayer != null) {
                    pendingTrackMediaId = null
                    activePlayer.setMediaItems(tracks, requestedTrackIndex, 0L)
                    activePlayer.prepare()
                    activePlayer.play()
                    replaceQueueOnConnect = false
                    clearEmptyQueueOnConnect = false
                } else if (activePlayer == null) {
                    if (pendingTrackMediaId != null && requestedTrackIndex < 0) {
                        // A completed scan proves the saved selection no longer exists.
                        pendingTrackMediaId = null
                    }
                    replaceQueueOnConnect = replaceQueueOnConnect || replaceQueue
                } else if (pendingTrackMediaId != null) {
                    // Keep the saved ID until the controller can resolve it, or discard it
                    // below if the completed library no longer contains that track.
                    pendingTrackMediaId = null
                    if (activePlayer.mediaItemCount == 0 || replaceQueue || replaceQueueOnConnect) {
                        activePlayer.setMediaItems(tracks)
                        activePlayer.prepare()
                        replaceQueueOnConnect = false
                    }
                } else if (
                    activePlayer.mediaItemCount == 0 || replaceQueue || replaceQueueOnConnect
                ) {
                    activePlayer.setMediaItems(tracks)
                    activePlayer.prepare()
                    replaceQueueOnConnect = false
                }
                updatePlaybackState()
            }
        }
        scanFuture = future
    }

    override fun onDestroy() {
        scanGeneration++
        scanFuture?.cancel(true)
        scanFuture = null
        scanExecutor.queue.clear()
        scanExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun playTrack(index: Int) {
        if (index !in tracks.indices) return
        val player = controller ?: run {
            pendingTrackMediaId = tracks[index].mediaId
            statusText.text = getString(R.string.moto_player_service_connecting)
            connectController()
            return
        }
        // Music and radio share one MediaSession. The current queue may therefore belong to
        // RadioBrowser; seeking to a local track index would start the station at that position.
        // Selecting a local track must first replace the shared queue with the scanned library.
        player.setMediaItems(tracks, index, 0L)
        player.prepare()
        player.play()
        updatePlaybackState()
    }

    private fun togglePlayback() {
        val player = controller ?: run {
            statusText.text = getString(R.string.moto_player_service_connecting)
            connectController()
            return
        }
        if (player.isPlaying) player.pause() else {
            if (player.mediaItemCount == 0 && tracks.isNotEmpty()) {
                player.setMediaItems(tracks)
                player.prepare()
            }
            if (player.mediaItemCount > 0) player.play()
        }
        updatePlaybackState()
    }

    private fun updatePlaybackState() {
        val player = controller ?: return
        val current = player.currentMediaItem
        titleText.text = current?.mediaMetadata?.title?.toString() ?: getString(R.string.moto_player_no_title)
        subtitleText.text = if (player.mediaItemCount > 0) {
            val position = getString(
                R.string.moto_player_track_position,
                player.currentMediaItemIndex + 1,
                player.mediaItemCount
            )
            val artist = current?.mediaMetadata?.artist?.toString()?.takeIf { it.isNotBlank() }
            val album = current?.mediaMetadata?.albumTitle?.toString()?.takeIf { it.isNotBlank() }
            val details = listOfNotNull(artist, album).joinToString(" · ")
            if (details.isBlank()) position else
                getString(R.string.moto_player_artist_album_position, details, position)
        } else {
            getString(R.string.moto_player_choose_track)
        }
        playPauseButton.text = getString(if (player.isPlaying) R.string.moto_player_pause else R.string.moto_player_play)
        if (::shuffleButton.isInitialized) {
            shuffleButton.text = getString(
                if (player.shuffleModeEnabled) R.string.moto_player_shuffle_on
                else R.string.moto_player_shuffle_off
            )
        }
        if (::repeatButton.isInitialized) {
            repeatButton.text = getString(when (player.repeatMode) {
                Player.REPEAT_MODE_ALL -> R.string.moto_player_repeat_all
                Player.REPEAT_MODE_ONE -> R.string.moto_player_repeat_one
                else -> R.string.moto_player_repeat_off
            })
        }
    }

    private fun button(label: String, primary: Boolean = false, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(if (primary) skin.accentText else skin.text)
            minHeight = dp(64)
            isClickable = true
            isFocusable = true
            background = skin.controlBackground(
                this@MotoMediaPlayerActivity,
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
        private const val STATE_PENDING_TRACK_MEDIA_ID = "pending_track_media_id"
    }
}
