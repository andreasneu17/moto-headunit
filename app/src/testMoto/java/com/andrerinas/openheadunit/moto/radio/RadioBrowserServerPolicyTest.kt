package com.andrerinas.openheadunit.moto.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RadioBrowserServerPolicyTest {

    @Test
    fun acceptsCanonicalRadioBrowserHosts() {
        assertEquals(
            "https://de1.api.radio-browser.info",
            RadioBrowserServerPolicy.httpsBaseUrl("de1.api.radio-browser.info")
        )
        assertEquals(
            "https://de1.api.radio-browser.info",
            RadioBrowserServerPolicy.parseBaseUrl("https://DE1.api.radio-browser.info")
        )
    }

    @Test
    fun rejectsLookalikeOrMalformedHosts() {
        assertNull(RadioBrowserServerPolicy.httpsBaseUrl("api.radio-browser.info"))
        assertNull(RadioBrowserServerPolicy.httpsBaseUrl("evil.api.radio-browser.info.example"))
        assertNull(RadioBrowserServerPolicy.httpsBaseUrl("evil.com/.api.radio-browser.info"))
        assertNull(RadioBrowserServerPolicy.httpsBaseUrl("de_1.api.radio-browser.info"))
        assertNull(RadioBrowserServerPolicy.httpsBaseUrl("-de.api.radio-browser.info"))
        assertNull(RadioBrowserServerPolicy.httpsBaseUrl("de-.api.radio-browser.info"))
        assertNull(RadioBrowserServerPolicy.httpsBaseUrl(
            "${"a".repeat(64)}.api.radio-browser.info"
        ))
    }

    @Test
    fun rejectsNonHttpsCredentialsPortsAndExtraUrlParts() {
        assertNull(RadioBrowserServerPolicy.parseBaseUrl("http://de1.api.radio-browser.info"))
        assertNull(RadioBrowserServerPolicy.parseBaseUrl("https://user@de1.api.radio-browser.info"))
        assertNull(RadioBrowserServerPolicy.parseBaseUrl("https://de1.api.radio-browser.info:8443"))
        assertNull(RadioBrowserServerPolicy.parseBaseUrl("https://de1.api.radio-browser.info/path"))
        assertNull(RadioBrowserServerPolicy.parseBaseUrl("https://de1.api.radio-browser.info?x=1"))
        assertNull(RadioBrowserServerPolicy.parseBaseUrl("https://de1.api.radio-browser.info#fragment"))
    }
}
