package com.andrerinas.openheadunit.moto.radio

import java.io.StringReader
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class RadioBrowserClientTest {

    @Test
    fun readsResponseAtExactCharacterLimit() {
        assertEquals(
            "station-json",
            RadioBrowserClient.readBounded(StringReader("station-json"), 12)
        )
    }

    @Test
    fun readsResponsesAcrossMultipleBufferChunks() {
        val response = "x".repeat(9_000)
        assertEquals(response, RadioBrowserClient.readBounded(StringReader(response), response.length))
    }

    @Test
    fun rejectsResponseAsSoonAsItExceedsCharacterLimit() {
        try {
            RadioBrowserClient.readBounded(StringReader("0123456789"), 9)
            fail("Expected an oversized response to be rejected")
        } catch (expected: IllegalStateException) {
            assertEquals("Radio Browser response too large", expected.message)
        }
    }

    @Test
    fun acceptsAnEmptyResponseWhenLimitIsZero() {
        assertEquals("", RadioBrowserClient.readBounded(StringReader(""), 0))
    }

    @Test
    fun rejectsNegativeCharacterLimit() {
        try {
            RadioBrowserClient.readBounded(StringReader(""), -1)
            fail("Expected a negative limit to be rejected")
        } catch (expected: IllegalArgumentException) {
            // Expected.
        }
    }
}
