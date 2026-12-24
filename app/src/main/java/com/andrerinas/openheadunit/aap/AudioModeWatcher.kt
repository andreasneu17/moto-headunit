package com.andrerinas.openheadunit.aap

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.andrerinas.openheadunit.utils.AppLog

/**
 * Watches the audio mode for the call raise, the second way into an episode: a call that only
 * registers after the projection was covered, which the confirm window cannot catch.
 *
 * The listener interface exists from API 31 only, and naming it in a class that the app loads on
 * an older unit fails before any version check can run: the verifier resolves it as soon as the
 * class holding the lambda is verified, which is the NoClassDefFoundError seen on Android 9. The
 * session that owns the listener is a nested class, so it is only loaded on units that have it,
 * and the caller holds an opaque handle instead of the type.
 */
object AudioModeWatcher {

    private const val TAG = "AudioModeWatcher"

    /** @return a handle for [stop], or null on a unit that does not have the listener. */
    fun start(context: Context, onMode: (Int) -> Unit): Any? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return Session(context.applicationContext, onMode).also { it.start() }
    }

    /** Reuses a paused session so a queued stop retry cannot unregister a resumed screen. */
    @SuppressLint("NewApi")
    fun resume(handle: Any?, onMode: (Int) -> Unit) {
        (handle as? Session)?.start(onMode)
    }

    fun stop(handle: Any?) {
        (handle as? Session)?.stop()
    }

    @SuppressLint("NewApi")
    @RequiresApi(Build.VERSION_CODES.S)
    private class Session(
        private val context: Context,
        onMode: (Int) -> Unit
    ) {
        // Cleared after bounded cleanup retries fail, so a platform-retained listener cannot
        // keep the projection Activity alive. A later resume installs the current callback.
        private var onModeCallback: ((Int) -> Unit)? = onMode
        private val mainHandler = Handler(Looper.getMainLooper())
        private var listener: AudioManager.OnModeChangedListener? = null
        private var stopAttempts = 0
        private var stopRetryScheduled = false
        private var stopRetry: Runnable? = null

        fun start(onMode: ((Int) -> Unit)? = null) {
            if (onMode != null) onModeCallback = onMode
            if (listener != null) {
                // A screen can resume while a transient stop retry is queued. Cancel it so
                // the retry cannot unregister the listener we are about to keep using.
                stopRetry?.let(mainHandler::removeCallbacks)
                stopRetry = null
                stopRetryScheduled = false
                stopAttempts = 0
                return
            }
            try {
                val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
                val registered = AudioManager.OnModeChangedListener { mode ->
                    onModeCallback?.invoke(mode)
                }
                manager.addOnModeChangedListener(ContextCompat.getMainExecutor(context), registered)
                listener = registered
            } catch (e: Exception) {
                AppLog.w(TAG, "the audio mode could not be watched: ${e.message}")
            }
        }

        fun stop() {
            val registered = listener ?: return
            if (stopRetryScheduled) return
            try {
                val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                    ?: throw IllegalStateException("AudioManager is unavailable")
                manager.removeOnModeChangedListener(registered)
                // Keep the handle until the platform confirms removal. Clearing it before the
                // Binder call succeeds would make a later stop attempt unable to retry.
                listener = null
                stopAttempts = 0
            } catch (e: Exception) {
                AppLog.w(TAG, "watching the audio mode could not be stopped: ${e.message}")
                if (stopAttempts < MAX_STOP_RETRIES) {
                    stopAttempts++
                    stopRetryScheduled = true
                    val retry = Runnable {
                        stopRetry = null
                        stopRetryScheduled = false
                        stop()
                    }
                    stopRetry = retry
                    mainHandler.postDelayed(retry, STOP_RETRY_DELAY_MS)
                } else {
                    // The platform may still retain the listener, but it must not retain
                    // the Activity callback after all bounded cleanup attempts are exhausted.
                    onModeCallback = null
                }
            }
        }

        private companion object {
            const val MAX_STOP_RETRIES = 3
            const val STOP_RETRY_DELAY_MS = 1_000L
        }
    }
}
