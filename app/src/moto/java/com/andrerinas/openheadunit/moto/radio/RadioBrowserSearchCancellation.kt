package com.andrerinas.openheadunit.moto.radio

import java.io.InterruptedIOException
import java.net.HttpURLConnection

/**
 * Cancels an in-flight directory request when the rider starts a newer search.
 *
 * The connection reference and cancellation flag are changed under the same monitor so a
 * connection created concurrently with cancel() is disconnected as soon as it is attached.
 */
internal class RadioBrowserSearchCancellation {
    @Volatile
    var isCancelled: Boolean = false
        private set

    private var activeConnection: HttpURLConnection? = null

    @Synchronized
    fun attach(connection: HttpURLConnection) {
        if (isCancelled) {
            connection.disconnect()
        } else {
            activeConnection = connection
        }
    }

    @Synchronized
    fun detach(connection: HttpURLConnection) {
        if (activeConnection === connection) activeConnection = null
    }

    @Synchronized
    fun cancel() {
        isCancelled = true
        activeConnection?.disconnect()
        activeConnection = null
    }

    fun throwIfCancelled() {
        if (isCancelled) throw InterruptedIOException("Radio Browser search cancelled")
    }
}
