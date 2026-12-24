package com.andrerinas.openheadunit.moto.radio

import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioBrowserSearchCancellationTest {

    @Test
    fun cancelDisconnectsTheCurrentHttpConnection() {
        val cancellation = RadioBrowserSearchCancellation()
        val connection = FakeConnection()
        cancellation.attach(connection)

        cancellation.cancel()

        assertTrue(cancellation.isCancelled)
        assertTrue(connection.disconnected)
    }

    @Test
    fun connectionAttachedAfterCancellationIsDisconnectedImmediately() {
        val cancellation = RadioBrowserSearchCancellation()
        cancellation.cancel()
        val connection = FakeConnection()

        cancellation.attach(connection)

        assertTrue(connection.disconnected)
    }

    @Test
    fun detachedConnectionIsNotDisconnectedByLaterCancellation() {
        val cancellation = RadioBrowserSearchCancellation()
        val connection = FakeConnection()
        cancellation.attach(connection)
        cancellation.detach(connection)

        cancellation.cancel()

        assertFalse(connection.disconnected)
    }

    @Test
    fun concurrentAttachAndCancelAlwaysDisconnectTheConnection() {
        val cancellation = RadioBrowserSearchCancellation()
        val connection = FakeConnection()
        val start = CountDownLatch(1)
        val attachThread = Thread {
            start.await()
            cancellation.attach(connection)
        }
        val cancelThread = Thread {
            start.await()
            cancellation.cancel()
        }

        attachThread.start()
        cancelThread.start()
        start.countDown()
        attachThread.join(2_000L)
        cancelThread.join(2_000L)

        assertFalse(attachThread.isAlive)
        assertFalse(cancelThread.isAlive)
        assertTrue(cancellation.isCancelled)
        assertTrue(connection.disconnected)
    }

    @Test
    fun cancelledSearchCanBeStoppedBeforeStartingANetworkCall() {
        val cancellation = RadioBrowserSearchCancellation()
        cancellation.cancel()

        try {
            cancellation.throwIfCancelled()
            throw AssertionError("Expected cancellation to be reported")
        } catch (_: InterruptedIOException) {
            // Expected.
        }
    }

    @Test
    fun interruptedWorkerCannotContinueRadioSearch() {
        val cancellation = RadioBrowserSearchCancellation()
        val worker = Thread.currentThread()
        worker.interrupt()
        try {
            cancellation.throwIfCancelled()
            throw AssertionError("Expected worker interruption to be reported")
        } catch (_: InterruptedIOException) {
            assertTrue(worker.isInterrupted)
        } finally {
            Thread.interrupted()
        }
    }

    private class FakeConnection : HttpURLConnection(URL("https://de1.api.radio-browser.info")) {
        var disconnected = false
            private set

        override fun disconnect() {
            disconnected = true
        }

        override fun usingProxy(): Boolean = false

        override fun connect() = Unit
    }
}
