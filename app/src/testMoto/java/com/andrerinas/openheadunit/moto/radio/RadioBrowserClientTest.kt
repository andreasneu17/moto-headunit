package com.andrerinas.openheadunit.moto.radio

import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import org.json.JSONObject
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class RadioBrowserClientTest {

    private fun stationJson(uuid: String, name: String, resolvedUrl: String, fallbackUrl: String): JSONObject =
        mock<JSONObject>().apply {
            whenever(optString("stationuuid")).thenReturn(uuid)
            whenever(optString("name")).thenReturn(name)
            whenever(optString("url_resolved")).thenReturn(resolvedUrl)
            whenever(optString("url")).thenReturn(fallbackUrl)
            whenever(optString("country")).thenReturn("")
            whenever(optString("countrycode")).thenReturn("")
            whenever(optString("language")).thenReturn("")
            whenever(optString("tags")).thenReturn("")
            whenever(optString("codec")).thenReturn("")
            whenever(optInt("bitrate", 0)).thenReturn(0)
            whenever(optInt("hls", 0)).thenReturn(0)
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

    @Test
    fun acceptsValidHttpAndHttpsStreamUrlsRegardlessOfSchemeCase() {
        assertEquals(true, RadioBrowserClient.isSupportedStreamUrl("https://radio.example/stream"))
        assertEquals(true, RadioBrowserClient.isSupportedStreamUrl("http://radio.example:8000/live"))
        assertEquals(true, RadioBrowserClient.isSupportedStreamUrl("HTTPS://RADIO.EXAMPLE/live"))
        assertEquals(true, RadioBrowserClient.isSupportedStreamUrl("HtTp://radio.example/live"))
    }

    @Test
    fun stationParserAcceptsUppercaseHttpsSchemeAndKeepsResolvedUrl() {
        val station = RadioBrowserClient.Station.fromJson(
            stationJson("station-1", "Test Radio", "HTTPS://radio.example/live", "http://fallback.example/live")
        )

        assertEquals("HTTPS://radio.example/live", station?.streamUrl)
    }

    @Test
    fun stationParserRejectsMalformedResolvedUrlInsteadOfPlayingIt() {
        val station = RadioBrowserClient.Station.fromJson(
            stationJson("station-2", "Broken Radio", "https:///missing-host", "https://valid.example/live")
        )

        assertEquals(null, station)
    }

    @Test
    fun rejectsUnsupportedOrMalformedStreamUrls() {
        listOf(
            "",
            "   ",
            "ftp://radio.example/stream",
            "https:/radio.example/stream",
            "https:///stream",
            "https://",
            "https://radio example/stream",
            "https://user:password@radio.example/stream",
            "http://radio.example:0/stream",
            "https://radio.example:65536/stream",
            "https://radio.example:/stream",
            "/relative/stream",
            "javascript:alert(1)"
        ).forEach { url ->
            assertEquals("Rejected URL: $url", false, RadioBrowserClient.isSupportedStreamUrl(url))
        }
    }
}
