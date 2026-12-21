package com.andrerinas.openheadunit.moto.radio

import java.net.URI
import java.util.Locale

/** Accept only canonical HTTPS hosts belonging to the public Radio Browser API. */
internal object RadioBrowserServerPolicy {
    private val allowedHost = Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.api\\.radio-browser\\.info")

    fun httpsBaseUrl(host: String): String? {
        val normalized = host.trim().lowercase(Locale.ROOT)
        if (!allowedHost.matches(normalized)) return null
        return "https://$normalized"
    }

    fun parseBaseUrl(value: String): String? {
        return try {
            val uri = URI(value.trim())
            if (!uri.scheme.equals("https", ignoreCase = true) ||
                uri.rawUserInfo != null ||
                uri.port != -1 ||
                !uri.rawPath.isNullOrEmpty() ||
                uri.rawQuery != null ||
                uri.rawFragment != null
            ) return null
            val host = uri.host ?: return null
            httpsBaseUrl(host)
        } catch (_: Exception) {
            null
        }
    }
}
