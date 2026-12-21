package com.andrerinas.openheadunit.moto.bluetooth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotoHeadsetConnectionPolicyTest {

    @Test
    fun directConnectIsOnlyAvailableFromAndroid17() {
        assertFalse(MotoHeadsetConnectionPolicy.supportsDirectDeviceConnection(36))
        assertTrue(MotoHeadsetConnectionPolicy.supportsDirectDeviceConnection(37))
    }

    @Test
    fun presenceObservationStartsOnAndroid16() {
        assertFalse(MotoHeadsetConnectionPolicy.supportsPresenceObservation(35))
        assertTrue(MotoHeadsetConnectionPolicy.supportsPresenceObservation(36))
    }

    @Test
    fun directConnectRequiresCompanionAssociationOnAndroid17() {
        assertTrue(MotoHeadsetConnectionPolicy.requiresCompanionAssociation(37, false))
        assertFalse(MotoHeadsetConnectionPolicy.requiresCompanionAssociation(37, true))
        assertFalse(MotoHeadsetConnectionPolicy.requiresCompanionAssociation(36, false))
    }

    @Test
    fun autoReconnectRequiresEverySafetyCondition() {
        val allowed = MotoHeadsetConnectionPolicy.shouldAttemptAutoReconnect(
            apiLevel = 37,
            enabled = true,
            hasConnectPermission = true,
            isAssociated = true,
            isConnected = false,
            nowElapsedMillis = 60_000L,
            lastAttemptElapsedMillis = 20_000L
        )
        assertTrue(allowed)

        assertFalse(MotoHeadsetConnectionPolicy.shouldAttemptAutoReconnect(
            apiLevel = 37, enabled = false, hasConnectPermission = true,
            isAssociated = true, isConnected = false,
            nowElapsedMillis = 60_000L, lastAttemptElapsedMillis = 0L
        ))
        assertFalse(MotoHeadsetConnectionPolicy.shouldAttemptAutoReconnect(
            apiLevel = 37, enabled = true, hasConnectPermission = false,
            isAssociated = true, isConnected = false,
            nowElapsedMillis = 60_000L, lastAttemptElapsedMillis = 0L
        ))
        assertFalse(MotoHeadsetConnectionPolicy.shouldAttemptAutoReconnect(
            apiLevel = 37, enabled = true, hasConnectPermission = true,
            isAssociated = false, isConnected = false,
            nowElapsedMillis = 60_000L, lastAttemptElapsedMillis = 0L
        ))
        assertFalse(MotoHeadsetConnectionPolicy.shouldAttemptAutoReconnect(
            apiLevel = 37, enabled = true, hasConnectPermission = true,
            isAssociated = true, isConnected = true,
            nowElapsedMillis = 60_000L, lastAttemptElapsedMillis = 0L
        ))
    }

    @Test
    fun autoReconnectCooldownBoundaryIsInclusiveAndApiGateIsEnforced() {
        assertFalse(MotoHeadsetConnectionPolicy.shouldAttemptAutoReconnect(
            apiLevel = 37, enabled = true, hasConnectPermission = true,
            isAssociated = true, isConnected = false,
            nowElapsedMillis = 64_999L, lastAttemptElapsedMillis = 35_000L
        ))
        assertTrue(MotoHeadsetConnectionPolicy.shouldAttemptAutoReconnect(
            apiLevel = 37, enabled = true, hasConnectPermission = true,
            isAssociated = true, isConnected = false,
            nowElapsedMillis = 65_000L, lastAttemptElapsedMillis = 35_000L
        ))
        assertFalse(MotoHeadsetConnectionPolicy.shouldAttemptAutoReconnect(
            apiLevel = 36, enabled = true, hasConnectPermission = true,
            isAssociated = true, isConnected = false,
            nowElapsedMillis = 65_000L, lastAttemptElapsedMillis = 0L
        ))
    }

    @Test
    fun autoReconnectRespectsCooldownButAllowsClockResetOrReboot() {
        assertFalse(MotoHeadsetConnectionPolicy.shouldAttemptAutoReconnect(
            apiLevel = 37, enabled = true, hasConnectPermission = true,
            isAssociated = true, isConnected = false,
            nowElapsedMillis = 50_000L, lastAttemptElapsedMillis = 35_000L
        ))
        assertTrue(MotoHeadsetConnectionPolicy.shouldAttemptAutoReconnect(
            apiLevel = 37, enabled = true, hasConnectPermission = true,
            isAssociated = true, isConnected = false,
            nowElapsedMillis = 10_000L, lastAttemptElapsedMillis = 35_000L
        ))
    }
}
