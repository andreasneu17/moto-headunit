package com.andrerinas.openheadunit.moto.bluetooth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotoHeadsetPresencePolicyTest {

    @Test
    fun skipsOnlyTheCurrentlyObservedCompanionAssociation() {
        assertTrue(MotoHeadsetPresencePolicy.isSameObservedAssociation(
            observedAddress = "AA:BB:CC:DD:EE:FF",
            targetAddress = "aa:bb:cc:dd:ee:ff",
            isObserving = true,
            storedAssociationId = 42,
            currentAssociationId = 42
        ))
        assertFalse(MotoHeadsetPresencePolicy.isSameObservedAssociation(
            observedAddress = "AA:BB:CC:DD:EE:FF",
            targetAddress = "AA:BB:CC:DD:EE:FF",
            isObserving = false,
            storedAssociationId = 42,
            currentAssociationId = 42
        ))
        assertFalse(MotoHeadsetPresencePolicy.isSameObservedAssociation(
            observedAddress = "AA:BB:CC:DD:EE:FF",
            targetAddress = "AA:BB:CC:DD:EE:FF",
            isObserving = true,
            storedAssociationId = 42,
            currentAssociationId = 43
        ))
        assertFalse(MotoHeadsetPresencePolicy.isSameObservedAssociation(
            observedAddress = "AA:BB:CC:DD:EE:FF",
            targetAddress = "AA:BB:CC:DD:EE:FF",
            isObserving = true,
            storedAssociationId = 42,
            currentAssociationId = -1
        ))
    }

    @Test
    fun acceptsOnlyTheSavedAssociationWhenOneIsKnown() {
        assertTrue(MotoHeadsetPresencePolicy.matchesPresenceEventAssociation(42, 42))
        assertFalse(MotoHeadsetPresencePolicy.matchesPresenceEventAssociation(43, 42))
        // Older installations do not yet have a saved association ID; address validation
        // against the current CompanionDeviceManager associations remains the fallback.
        assertTrue(MotoHeadsetPresencePolicy.matchesPresenceEventAssociation(43, -1))
    }

    @Test
    fun identifiesOnlyRemovalOfTheSavedAssociation() {
        assertTrue(MotoHeadsetPresencePolicy.isSavedAssociationRemoval(42, 42))
        assertFalse(MotoHeadsetPresencePolicy.isSavedAssociationRemoval(43, 42))
        assertFalse(MotoHeadsetPresencePolicy.isSavedAssociationRemoval(42, -1))
    }

    @Test
    fun acceptsPresenceFromCurrentBoot() {
        assertTrue(MotoHeadsetPresencePolicy.isNearby(
            blePresent = true,
            eventElapsedMillis = 10_000L,
            eventBootCount = 8L,
            nowElapsedMillis = 15_000L,
            currentBootCount = 8L,
            eventBootEpochMillis = 0L,
            currentBootEpochMillis = 0L
        ))
    }

    @Test
    fun rejectsPresenceFromPreviousBoot() {
        assertFalse(MotoHeadsetPresencePolicy.isNearby(
            blePresent = true,
            eventElapsedMillis = 10_000L,
            eventBootCount = 7L,
            nowElapsedMillis = 15_000L,
            currentBootCount = 8L,
            eventBootEpochMillis = 0L,
            currentBootEpochMillis = 0L
        ))
    }

    @Test
    fun rejectsMissingOrFutureTimestamps() {
        assertFalse(MotoHeadsetPresencePolicy.isNearby(true, 0L, 8L, 15_000L, 8L, 0L, 0L))
        assertFalse(MotoHeadsetPresencePolicy.isNearby(true, 20_000L, 8L, 15_000L, 8L, 0L, 0L))
        assertFalse(MotoHeadsetPresencePolicy.isNearby(true, 10_000L, 8L, 0L, 8L, 0L, 0L))
    }

    @Test
    fun usesBootEpochWhenSystemBootCountIsUnavailable() {
        assertTrue(MotoHeadsetPresencePolicy.isNearby(
            blePresent = true,
            eventElapsedMillis = 10_000L,
            eventBootCount = -1L,
            nowElapsedMillis = 15_000L,
            currentBootCount = -1L,
            eventBootEpochMillis = 1_700_000_000_000L,
            currentBootEpochMillis = 1_700_000_000_001L
        ))
        assertFalse(MotoHeadsetPresencePolicy.isNearby(
            blePresent = true,
            eventElapsedMillis = 10_000L,
            eventBootCount = -1L,
            nowElapsedMillis = 15_000L,
            currentBootCount = -1L,
            eventBootEpochMillis = 1_699_999_000_000L,
            currentBootEpochMillis = 1_700_000_000_000L
        ))
    }

    @Test
    fun rejectsMissingOrExtremeFallbackBootEpochs() {
        assertFalse(MotoHeadsetPresencePolicy.bootEpochMatches(0L, 1_700_000_000_000L))
        assertFalse(MotoHeadsetPresencePolicy.bootEpochMatches(Long.MIN_VALUE, 1L))
        assertFalse(MotoHeadsetPresencePolicy.bootEpochMatches(1L, Long.MAX_VALUE))
    }

    @Test
    fun rejectsFalsePresenceRegardlessOfTimestamp() {
        assertFalse(MotoHeadsetPresencePolicy.isNearby(false, 10_000L, 8L, 15_000L, 8L, 0L, 0L))
    }

    @Test
    fun bootEpochFallbackAcceptsValuesInsideButNotAtTheToleranceBoundary() {
        val reference = 1_700_000_000_000L
        assertTrue(MotoHeadsetPresencePolicy.bootEpochMatches(reference + 119_999L, reference))
        assertTrue(MotoHeadsetPresencePolicy.bootEpochMatches(reference - 119_999L, reference))
        assertFalse(MotoHeadsetPresencePolicy.bootEpochMatches(reference + 120_000L, reference))
        assertFalse(MotoHeadsetPresencePolicy.bootEpochMatches(reference - 120_000L, reference))
    }
}
