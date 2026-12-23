package com.andrerinas.openheadunit.moto.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.companion.CompanionDeviceService
import android.companion.DevicePresenceEvent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.andrerinas.openheadunit.utils.BluetoothHelper

/**
 * System-bound companion service for best-effort headset reconnection.
 *
 * The system may bind this service while an associated headset is nearby. A BLE_APPEARED event
 * is useful for dual-mode helmet systems that advertise BLE as well as Classic audio; Classic-only
 * devices can only report profile/ACL connection changes, so their reconnect behavior still
 * depends on the Android Bluetooth stack and headset firmware.
 */
class MotoHeadsetPresenceService : CompanionDeviceService() {

    @SuppressLint("MissingPermission")
    override fun onDevicePresenceEvent(event: DevicePresenceEvent) {
        super.onDevicePresenceEvent(event)
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val storedAssociationId = prefs.getInt(KEY_PRESENCE_ASSOCIATION_ID, -1)

        // EVENT_ASSOCIATION_REMOVED was added in the Android 16 QPR extension. Reflect it so
        // this source remains buildable with compileSdk 36 while newer system images can clean up.
        if (isAssociationRemovedEvent(event.event)) {
            if (MotoHeadsetPresencePolicy.isSavedAssociationRemoval(
                    eventAssociationId = event.associationId,
                    storedAssociationId = storedAssociationId
                )
            ) {
                val now = SystemClock.elapsedRealtime()
                prefs.edit()
                    .putBoolean(KEY_PRESENCE_OBSERVING, false)
                    .remove(KEY_PRESENCE_OBSERVED_ADDRESS)
                    .remove(KEY_PRESENCE_ASSOCIATION_ID)
                    .putBoolean(KEY_BLE_PRESENT, false)
                    .putLong(KEY_BLE_PRESENCE_UPDATED, now)
                    .putLong(KEY_BLE_PRESENCE_BOOT_COUNT, currentBootCount())
                    .putLong(KEY_BLE_PRESENCE_BOOT_EPOCH, currentBootEpoch())
                    .apply()
                sendBroadcast(Intent(ACTION_BLE_PRESENCE_CHANGED).setPackage(packageName))
            }
            return
        }

        if (event.event != DevicePresenceEvent.EVENT_BLE_APPEARED &&
            event.event != DevicePresenceEvent.EVENT_BLE_DISAPPEARED &&
            event.event != DevicePresenceEvent.EVENT_BT_CONNECTED &&
            event.event != DevicePresenceEvent.EVENT_BT_DISCONNECTED
        ) return

        if (!prefs.getBoolean(KEY_AUTO_RECONNECT, false) ||
            !prefs.getBoolean(KEY_PRESENCE_OBSERVING, false)
        ) return
        val preferredAddress = prefs.getString(KEY_PREFERRED_ADDRESS, null) ?: return
        if (!MotoHeadsetPresencePolicy.matchesPresenceEventAssociation(
                eventAssociationId = event.associationId,
                storedAssociationId = storedAssociationId
            )
        ) return

        val manager = getSystemService(android.companion.CompanionDeviceManager::class.java) ?: return
        val belongsToPreferred = try {
            manager.myAssociations.any { association ->
                association.id == event.associationId &&
                    association.deviceMacAddress?.toString()?.equals(preferredAddress, ignoreCase = true) == true
            }
        } catch (_: Exception) {
            false
        }
        if (!belongsToPreferred) return

        // Android 16 can report BLE range changes even though direct BluetoothDevice.connect()
        // is not available until Android 17. Persist the range state for the cockpit either way.
        val now = SystemClock.elapsedRealtime()
        when (event.event) {
            DevicePresenceEvent.EVENT_BLE_APPEARED -> prefs.edit()
                .putBoolean(KEY_BLE_PRESENT, true)
                .putLong(KEY_BLE_PRESENCE_UPDATED, now)
                .putLong(KEY_BLE_PRESENCE_BOOT_COUNT, currentBootCount())
                .putLong(KEY_BLE_PRESENCE_BOOT_EPOCH, currentBootEpoch())
                .apply()
            DevicePresenceEvent.EVENT_BLE_DISAPPEARED -> prefs.edit()
                .putBoolean(KEY_BLE_PRESENT, false)
                .putLong(KEY_BLE_PRESENCE_UPDATED, now)
                .putLong(KEY_BLE_PRESENCE_BOOT_COUNT, currentBootCount())
                .putLong(KEY_BLE_PRESENCE_BOOT_EPOCH, currentBootEpoch())
                .apply()
        }
        // Refresh the cockpit for both BLE range changes and Classic Bluetooth profile state
        // changes. The UI queries Android's actual connection state; the broadcast carries no data.
        sendBroadcast(
            Intent(ACTION_BLE_PRESENCE_CHANGED).setPackage(packageName)
        )

        // API 36 provides presence information only; the public direct connection operation
        // is available from API 37. Older Android versions keep the system reconnect behavior.
        if (Build.VERSION.SDK_INT < ANDROID_17_API) return
        if (event.event != DevicePresenceEvent.EVENT_BLE_APPEARED &&
            event.event != DevicePresenceEvent.EVENT_BT_DISCONNECTED
        ) return
        attemptConnect(preferredAddress, prefs)
    }

    private fun isAssociationRemovedEvent(eventId: Int): Boolean {
        return try {
            DevicePresenceEvent::class.java
                .getField("EVENT_ASSOCIATION_REMOVED")
                .getInt(null) == eventId
        } catch (_: Exception) {
            false
        }
    }

    private fun currentBootCount(): Long {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return -1L
        return try {
            android.provider.Settings.Global.getInt(
                contentResolver,
                android.provider.Settings.Global.BOOT_COUNT,
                -1
            ).toLong()
        } catch (_: Exception) {
            -1L
        }
    }

    private fun currentBootEpoch(): Long =
        System.currentTimeMillis() - SystemClock.elapsedRealtime()

    @SuppressLint("MissingPermission")
    private fun attemptConnect(
        address: String,
        prefs: android.content.SharedPreferences
    ) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
            != PackageManager.PERMISSION_GRANTED
        ) return

        val now = SystemClock.elapsedRealtime()
        val previousAttempt = prefs.getLong(KEY_LAST_AUTO_ATTEMPT, 0L)

        val adapter = try {
            BluetoothHelper.getBluetoothAdapter(this)
        } catch (_: Exception) {
            null
        } ?: return
        val enabled = try {
            adapter.isEnabled
        } catch (_: SecurityException) {
            false
        }
        if (!enabled) return

        val device = try {
            adapter.getRemoteDevice(address)
        } catch (_: Exception) {
            null
        } ?: return
        if (device.bondState != android.bluetooth.BluetoothDevice.BOND_BONDED) return

        val isConnected = try {
            BluetoothDeviceState.isConnected(device)
        } catch (_: Exception) {
            false
        }
        if (!MotoHeadsetConnectionPolicy.shouldAttemptAutoReconnect(
                apiLevel = Build.VERSION.SDK_INT,
                enabled = prefs.getBoolean(KEY_AUTO_RECONNECT, false),
                hasConnectPermission = true,
                isAssociated = true,
                isConnected = isConnected,
                nowElapsedMillis = now,
                lastAttemptElapsedMillis = previousAttempt
            )
        ) return

        // Persist the attempt before calling Android so repeated presence events cannot create
        // a rapid reconnect loop if the remote headset is still out of range.
        prefs.edit().putLong(KEY_LAST_AUTO_ATTEMPT, now).apply()
        try {
            android.bluetooth.BluetoothDevice::class.java.getMethod("connect").invoke(device)
        } catch (_: Exception) {
            // API 37 reflection is deliberately best effort. The system Bluetooth stack still
            // owns ordinary reconnect behavior for paired devices on older Android releases.
        }
    }

    private object BluetoothDeviceState {
        fun isConnected(device: android.bluetooth.BluetoothDevice): Boolean {
            return try {
                android.bluetooth.BluetoothDevice::class.java
                    .getMethod("isConnected")
                    .invoke(device) as? Boolean ?: false
            } catch (_: Exception) {
                false
            }
        }
    }

    companion object {
        const val ACTION_BLE_PRESENCE_CHANGED =
            "com.andrerinas.openheadunit.moto.bluetooth.BLE_PRESENCE_CHANGED"
        private const val PREFS_NAME = "moto_helmet_settings"
        private const val KEY_PREFERRED_ADDRESS = "preferred_address"
        private const val KEY_AUTO_RECONNECT = "auto_reconnect"
        private const val KEY_LAST_AUTO_ATTEMPT = "last_auto_attempt_elapsed"
        private const val KEY_PRESENCE_OBSERVING = "presence_observing"
        private const val KEY_PRESENCE_OBSERVED_ADDRESS = "presence_observed_address"
        private const val KEY_PRESENCE_ASSOCIATION_ID = "presence_observed_association_id"
        private const val KEY_BLE_PRESENT = "preferred_ble_present"
        private const val KEY_BLE_PRESENCE_UPDATED = "preferred_ble_presence_updated_elapsed"
        private const val KEY_BLE_PRESENCE_BOOT_COUNT = "preferred_ble_presence_boot_count"
        private const val KEY_BLE_PRESENCE_BOOT_EPOCH = "preferred_ble_presence_boot_epoch"
        private const val ANDROID_17_API = 37
    }
}
