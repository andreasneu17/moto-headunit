package com.andrerinas.openheadunit.moto.radio

import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class RadioBrowserClientTest {

    @Test
    fun acceptsCaseInsensitiveHttpStreamUrlSchemes() {
        val station = org.json.JSONObject()
            .put("stationuuid", "station-1")
            .put("name", "Test station")
            .put("url_resolved", "HTTPS://stream.example/radio")

        assertEquals(
            "HTTPS://stream.example/radio",
            RadioBrowserClient.Station.fromJson(station)?.streamUrl
        )
    }

    @Test
    fun rejectsNonHttpStreamUrlSchemes() {
        val station = org.json.JSONObject()
            .put("stationuuid", "station-1")
            .put("name", "Test station")
            .put("url_resolved", "javascript:alert(1)")

        assertEquals(null, RadioBrowserClient.Station.fromJson(station))
    }

    @Test
    fun readsResponseAtExactByteLimit() {
        val response = "station-json"
        assertEquals(
            response,
            RadioBrowserClient.readBounded(
                ByteArrayInputStream(response.toByteArray(StandardCharsets.UTF_8)),
                response.toByteArray(StandardCharsets.UTF_8).size
            )
        )
    }

    @Test
    fun readsResponsesAcrossMultipleBufferChunks() {
        val response = "x".repeat(9_000)
        assertEquals(
            response,
            RadioBrowserClient.readBounded(
                ByteArrayInputStream(response.toByteArray(StandardCharsets.UTF_8)),
                response.length
            )
        )
    }

    @Test
    fun rejectsResponseAsSoonAsItExceedsByteLimit() {
        try {
            RadioBrowserClient.readBounded(
                ByteArrayInputStream("0123456789".toByteArray(StandardCharsets.UTF_8)),
                9
            )
            fail("Expected an oversized response to be rejected")
        } catch (expected: IllegalStateException) {
            assertEquals("Radio Browser response too large", expected.message)
        }
    }

    @Test
    fun countsUtf8BytesRatherThanUnicodeCharacters() {
        val response = "€€€€"
        val bytes = response.toByteArray(StandardCharsets.UTF_8)
        assertEquals(12, bytes.size)
        try {
            RadioBrowserClient.readBounded(ByteArrayInputStream(bytes), 11)
            fail("Expected multibyte UTF-8 data to exceed an 11-byte limit")
        } catch (expected: IllegalStateException) {
            assertEquals("Radio Browser response too large", expected.message)
        }
    }

    @Test
    fun acceptsAnEmptyResponseWhenLimitIsZero() {
        assertEquals(
            "",
            RadioBrowserClient.readBounded(ByteArrayInputStream(ByteArray(0)), 0)
        )
    }

    @Test
    fun rejectsNegativeByteLimit() {
        try {
            RadioBrowserClient.readBounded(ByteArrayInputStream(ByteArray(0)), -1)
            fail("Expected a negative limit to be rejected")
        } catch (expected: IllegalArgumentException) {
            // Expected.
        }
    }
}
