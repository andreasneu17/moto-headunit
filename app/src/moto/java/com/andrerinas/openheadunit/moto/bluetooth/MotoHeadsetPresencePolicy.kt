package com.andrerinas.openheadunit.moto.bluetooth

/** Validates the cached BLE range state against the monotonic clock and Android boot marker. */
internal object MotoHeadsetPresencePolicy {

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
        currentBootCount: Long,
        eventBootEpochMillis: Long,
        currentBootEpochMillis: Long
    ): Boolean {
        if (!blePresent || eventElapsedMillis <= 0L || nowElapsedMillis <= 0L ||
            nowElapsedMillis < eventElapsedMillis
        ) return false
        if (eventBootCount >= 0L && currentBootCount >= 0L) {
            return eventBootCount == currentBootCount
        }
        // Older devices or restricted builds may not expose BOOT_COUNT. In that case,
        // compare the wall-clock estimate of the boot epoch and fail closed if unavailable.
        return bootEpochMatches(eventBootEpochMillis, currentBootEpochMillis)
    }

    internal fun bootEpochMatches(eventBootEpochMillis: Long, currentBootEpochMillis: Long): Boolean {
        if (eventBootEpochMillis <= 0L || currentBootEpochMillis <= 0L) return false
        val difference = try {
            java.lang.Math.subtractExact(eventBootEpochMillis, currentBootEpochMillis)
        } catch (_: ArithmeticException) {
            return false
        }
        return difference > -BOOT_EPOCH_TOLERANCE_MS &&
            difference < BOOT_EPOCH_TOLERANCE_MS
    }

    private const val BOOT_EPOCH_TOLERANCE_MS = 120_000L
}
