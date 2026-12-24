package com.andrerinas.openheadunit.moto.radio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioBrowserStreamPolicyTest {
    @Test
    fun acceptsHttpAndHttpsSchemesCaseInsensitively() {
        assertTrue(RadioBrowserStreamPolicy.isHttpUrl("http://stream.example/radio"))
        assertTrue(RadioBrowserStreamPolicy.isHttpUrl("https://stream.example/radio"))
        assertTrue(RadioBrowserStreamPolicy.isHttpUrl("HTTP://stream.example/radio"))
        assertTrue(RadioBrowserStreamPolicy.isHttpUrl("HTTPS://stream.example/radio"))
        assertTrue(RadioBrowserStreamPolicy.isHttpUrl("HtTpS://stream.example/radio"))
        assertTrue(RadioBrowserStreamPolicy.isHttpUrl("https://192.0.2.10:8443/live?token=abc"))
        assertTrue(RadioBrowserStreamPolicy.isHttpUrl("https://[2001:db8::1]:8443/live"))
    }

    @Test
    fun rejectsNonHttpSchemesAndMalformedPrefixes() {
        assertFalse(RadioBrowserStreamPolicy.isHttpUrl("javascript:alert(1)"))
        assertFalse(RadioBrowserStreamPolicy.isHttpUrl("file:///music.mp3"))
        assertFalse(RadioBrowserStreamPolicy.isHttpUrl("ftp://stream.example/radio"))
        assertFalse(RadioBrowserStreamPolicy.isHttpUrl(" https://stream.example/radio"))
        assertFalse(RadioBrowserStreamPolicy.isHttpUrl(""))
        assertFalse(RadioBrowserStreamPolicy.isHttpUrl("https://"))
        assertFalse(RadioBrowserStreamPolicy.isHttpUrl("http:///missing-host"))
        assertFalse(RadioBrowserStreamPolicy.isHttpUrl("https://stream.example/invalid path"))
        assertFalse(RadioBrowserStreamPolicy.isHttpUrl("//stream.example/radio"))
    }

    @Test
    fun rejectsExcessivelyLongStreamUrls() {
        val oversizedUrl = "https://stream.example/" + "a".repeat(2_048)
        assertFalse(RadioBrowserStreamPolicy.isHttpUrl(oversizedUrl))
    }

    @Test
    fun rejectsEmbeddedCredentialsAndInvalidPorts() {
        assertFalse(RadioBrowserStreamPolicy.isHttpUrl("https://user:secret@stream.example/live"))
        assertFalse(RadioBrowserStreamPolicy.isHttpUrl("https://stream.example:0/live"))
        assertFalse(RadioBrowserStreamPolicy.isHttpUrl("https://stream.example:65536/live"))
    }
}
