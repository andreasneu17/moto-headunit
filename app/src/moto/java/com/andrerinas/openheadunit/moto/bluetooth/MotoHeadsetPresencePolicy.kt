package com.andrerinas.openheadunit.moto.bluetooth

/** Validates the cached BLE range state against the monotonic clock and Android boot marker. */
internal object MotoHeadsetPresencePolicy {
    private const val MAX_PRESENCE_AGE_MILLIS = 10L * 60L * 1_000L

    fun matchesPresenceEventAssociation(
        eventAssociationId: Int,
        storedAssociationId: Int
    ): Boolean = storedAssociationId < 0 || eventAssociationId == storedAssociationId

    fun isSavedAssociationRemoval(
        eventAssociationId: Int,
        storedAssociationId: Int
    ): Boolean = storedAssociationId >= 0 && eventAssociationId == storedAssociationId

    fun isSameObservedAssociation(
        observedAddress: String?,
        targetAddress: String,
        isObserving: Boolean,
        storedAssociationId: Int,
        currentAssociationId: Int
    ): Boolean =
        isObserving &&
            observedAddress.equals(targetAddress, ignoreCase = true) &&
            currentAssociationId >= 0 &&
            storedAssociationId == currentAssociationId

    fun isNearby(
        blePresent: Boolean,
        eventElapsedMillis: Long,
        eventBootCount: Long,
        nowElapsedMillis: Long,
        currentBootCount: Long
    ): Boolean {
        if (!blePresent || eventElapsedMillis <= 0L || nowElapsedMillis <= 0L ||
            nowElapsedMillis < eventElapsedMillis
        ) return false
        if (eventBootCount >= 0L && currentBootCount >= 0L &&
            eventBootCount != currentBootCount
        ) return false
        // Presence notifications can be missed while the process/device is unavailable.
        // Never keep a stale "nearby" indication indefinitely.
        return nowElapsedMillis - eventElapsedMillis <= MAX_PRESENCE_AGE_MILLIS
    }
}
