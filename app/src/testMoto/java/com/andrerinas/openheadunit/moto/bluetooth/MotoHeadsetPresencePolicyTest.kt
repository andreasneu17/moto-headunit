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
            currentBootCount = 8L
        ))
    }

    @Test
    fun rejectsPresenceFromPreviousBoot() {
        assertFalse(MotoHeadsetPresencePolicy.isNearby(
            blePresent = true,
            eventElapsedMillis = 10_000L,
            eventBootCount = 7L,
            nowElapsedMillis = 15_000L,
            currentBootCount = 8L
        ))
    }

    @Test
    fun rejectsMissingOrFutureTimestamps() {
        assertFalse(MotoHeadsetPresencePolicy.isNearby(true, 0L, 8L, 15_000L, 8L))
        assertFalse(MotoHeadsetPresencePolicy.isNearby(true, 20_000L, 8L, 15_000L, 8L))
        assertFalse(MotoHeadsetPresencePolicy.isNearby(true, 10_000L, 8L, 0L, 8L))
    }

    @Test
    fun canUseMonotonicTimestampWhenBootCountIsUnavailable() {
        assertTrue(MotoHeadsetPresencePolicy.isNearby(true, 10_000L, -1L, 15_000L, -1L))
    }

    @Test
    fun rejectsFalsePresenceRegardlessOfTimestamp() {
        assertFalse(MotoHeadsetPresencePolicy.isNearby(false, 10_000L, 8L, 15_000L, 8L))
    }
}
