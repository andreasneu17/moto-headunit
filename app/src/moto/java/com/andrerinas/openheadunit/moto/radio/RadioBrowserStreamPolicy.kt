package com.andrerinas.openheadunit.moto.radio

import java.net.URI

/** Pure URL validation for station streams returned by Radio Browser. */
internal object RadioBrowserStreamPolicy {
    fun isHttpUrl(value: String): Boolean {
        if (value.isBlank()) return false
        return try {
            val uri = URI(value)
            val validPort = uri.port == -1 || uri.port in 1..65_535
            (uri.scheme.equals("http", ignoreCase = true) ||
                uri.scheme.equals("https", ignoreCase = true)) &&
                !uri.host.isNullOrBlank() &&
                uri.rawUserInfo == null &&
                validPort
        } catch (_: Exception) {
            false
        }
    }
}
