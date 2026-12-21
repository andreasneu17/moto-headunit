package com.andrerinas.openheadunit.moto.bluetooth

/** Pure platform/permission policy for the optional direct Moto headset controls. */
internal object MotoHeadsetConnectionPolicy {
    const val API_ANDROID_16 = 36
    const val API_ANDROID_17 = 37
    const val AUTO_RECONNECT_COOLDOWN_MS = 30_000L

    fun supportsPresenceObservation(apiLevel: Int): Boolean =
        apiLevel >= API_ANDROID_16

    fun supportsDirectDeviceConnection(apiLevel: Int): Boolean =
        apiLevel >= API_ANDROID_17

    fun requiresCompanionAssociation(apiLevel: Int, isAssociated: Boolean): Boolean =
        supportsDirectDeviceConnection(apiLevel) && !isAssociated

    fun shouldAttemptAutoReconnect(
        apiLevel: Int,
        enabled: Boolean,
        hasConnectPermission: Boolean,
        isAssociated: Boolean,
        isConnected: Boolean,
        nowElapsedMillis: Long,
        lastAttemptElapsedMillis: Long
    ): Boolean {
        if (!supportsDirectDeviceConnection(apiLevel) ||
            !enabled ||
            !hasConnectPermission ||
            !isAssociated ||
            isConnected
        ) return false

        if (lastAttemptElapsedMillis <= 0L || nowElapsedMillis < lastAttemptElapsedMillis) {
            return true
        }
        return nowElapsedMillis - lastAttemptElapsedMillis >= AUTO_RECONNECT_COOLDOWN_MS
    }
}
