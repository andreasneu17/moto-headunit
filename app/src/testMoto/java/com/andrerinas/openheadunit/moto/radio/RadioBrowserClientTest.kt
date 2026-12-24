package com.andrerinas.openheadunit.moto.radio

import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.json.JSONObject
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RadioBrowserClientTest {

    @Test
    fun boundsSearchFieldsBeforeBuildingCacheKeysAndRequests() {
        val oversized = RadioBrowserClient.Search(
            name = "N".repeat(500),
            countryCode = "C".repeat(50),
            language = "L".repeat(500),
            tag = "T".repeat(500)
        )
        val bounded = RadioBrowserClient.Search(
            name = "N".repeat(160),
            countryCode = "C".repeat(8),
            language = "L".repeat(128),
            tag = "T".repeat(128)
        )

        assertEquals(160, oversized.normalizedName().length)
        assertEquals(8, oversized.normalizedCountryCode().length)
        assertEquals(128, oversized.normalizedLanguage().length)
        assertEquals(128, oversized.normalizedTag().length)
        assertEquals(bounded.cacheKey(), oversized.cacheKey())
    }

    @Test
    fun boundsProviderControlledStationMetadata() {
        val station = RadioBrowserClient.Station.fromJson(
            JSONObject()
                .put("stationuuid", "station-id")
                .put("name", "N".repeat(500))
                .put("url_resolved", "https://stream.example/live")
                .put("country", "C".repeat(500))
                .put("tags", "T".repeat(2_000))
                .put("bitrate", 50_000)
        )

        assertNotNull(station)
        val parsed = station ?: throw AssertionError("Expected a valid station")
        assertEquals(160, parsed.name.length)
        assertEquals(100, parsed.country.length)
        assertEquals(512, parsed.tags.length)
        assertEquals(1_000, parsed.bitrate)
    }

    @Test
    fun normalizesCountryCodesWithoutDependingOnDeviceLocale() {
        val previousLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale("tr", "TR"))
            val lowercase = RadioBrowserClient.Search(countryCode = "in")
            val uppercase = RadioBrowserClient.Search(countryCode = "IN")

            assertEquals("IN", lowercase.normalizedCountryCode())
            assertEquals(uppercase.cacheKey(), lowercase.cacheKey())
        } finally {
            Locale.setDefault(previousLocale)
        }
    }

    @Test
    fun rejectsStationWithOversizedIdentifier() {
        val station = RadioBrowserClient.Station.fromJson(
            JSONObject()
                .put("stationuuid", "x".repeat(65))
                .put("name", "Valid station")
                .put("url_resolved", "https://stream.example/live")
        )

        assertNull(station)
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
