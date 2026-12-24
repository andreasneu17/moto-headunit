package com.andrerinas.openheadunit.moto.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class RadioBrowserSearchTest {

    @Test
    fun cacheKeyNormalizesTextAndKeepsLimitAsString() {
        val first = RadioBrowserClient.Search(
            name = "Rock",
            countryCode = "DE",
            language = "German",
            tag = "Classic",
            limit = 80
        )
        val second = RadioBrowserClient.Search(
            name = " rock ",
            countryCode = "de",
            language = "GERMAN",
            tag = "CLASSIC",
            limit = 80
        )

        assertEquals(first.cacheKey(), second.cacheKey())
    }

    @Test
    fun cacheKeySeparatesDifferentFilters() {
        val german = RadioBrowserClient.Search(countryCode = "DE")
        val austrian = RadioBrowserClient.Search(countryCode = "AT")
        val differentLimit = RadioBrowserClient.Search(countryCode = "DE", limit = 40)

        assertNotEquals(german.cacheKey(), austrian.cacheKey())
        assertNotEquals(german.cacheKey(), differentLimit.cacheKey())
    }

    @Test
    fun cacheKeyCannotCollideWhenFiltersContainSeparators() {
        val first = RadioBrowserClient.Search(name = "a|b", countryCode = "c")
        val second = RadioBrowserClient.Search(name = "a", countryCode = "b|c")

        assertNotEquals(first.cacheKey(), second.cacheKey())
    }

    @Test
    fun cacheKeyUsesTheEffectiveClampedLimit() {
        val maximum = RadioBrowserClient.Search(limit = 200)
        val aboveMaximum = RadioBrowserClient.Search(limit = 500)

        assertEquals(maximum.cacheKey(), aboveMaximum.cacheKey())
    }

    @Test
    fun cacheKeySeparatesEachSearchField() {
        val byName = RadioBrowserClient.Search(name = "Jazz")
        val byTag = RadioBrowserClient.Search(tag = "Jazz")

        assertNotEquals(byName.cacheKey(), byTag.cacheKey())
    }
}
