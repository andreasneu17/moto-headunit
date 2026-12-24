package com.andrerinas.openheadunit.moto.radio

import java.net.URI

/** Pure URL validation for station streams returned by Radio Browser. */
internal object RadioBrowserStreamPolicy {
    private const val MAX_URL_LENGTH = 2_048

    fun isHttpUrl(value: String): Boolean {
        if (value.isBlank() || value.length > MAX_URL_LENGTH) return false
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
