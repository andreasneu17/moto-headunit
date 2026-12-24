package com.andrerinas.openheadunit.moto.radio

/** Pure URL-scheme validation for station streams returned by Radio Browser. */
internal object RadioBrowserStreamPolicy {
    fun isHttpUrl(value: String): Boolean =
        value.startsWith("http://", ignoreCase = true) ||
            value.startsWith("https://", ignoreCase = true)
}
