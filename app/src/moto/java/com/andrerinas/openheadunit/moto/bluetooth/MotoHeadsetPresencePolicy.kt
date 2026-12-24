package com.andrerinas.openheadunit.moto.bluetooth

/** Validates the cached BLE range state against the monotonic clock and Android boot marker. */
internal object MotoHeadsetPresencePolicy {
    fun matchesPresenceEventAssociation(
        eventAssociationId: Int,
        storedAssociationId: Int
    ): Boolean = eventAssociationId >= 0 &&
        (storedAssociationId < 0 || eventAssociationId == storedAssociationId)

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
        // Companion presence callbacks describe state transitions, not periodic heartbeats.
        // Keep APPEARED valid until DISAPPEARED or a reboot marker invalidates it; an age
        // timeout would incorrectly mark a headset absent during a long ride.
        return true
    }
}
