package com.andrerinas.openheadunit.moto.bluetooth

import com.andrerinas.openheadunit.moto.theme.MotoSkinPalette

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.CompanionDeviceManager
import android.companion.ObservingDevicePresenceRequest
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import java.util.Locale
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.andrerinas.openheadunit.R
import com.andrerinas.openheadunit.utils.BluetoothHelper

/** Motorcycle helmet/intercom manager; connection operations are delegated to public Android APIs. */
class MotoHeadsetActivity : AppCompatActivity() {
    private val skin by lazy { MotoSkinPalette.load(this) }
    private val BACKGROUND: Int get() = skin.background
    private val PANEL: Int get() = skin.panel
    private val BORDER: Int get() = skin.border
    private val MUTED: Int get() = skin.muted
    private val ACCENT: Int get() = skin.accent


    private lateinit var statusText: TextView
    private lateinit var preferredText: TextView
    private lateinit var deviceList: LinearLayout
    private var autoReconnectButton: TextView? = null

    private val preferences by lazy {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
    }

    private var pendingAssociationDevice: BluetoothDevice? = null
    private var pendingAssociationDisconnectAfter = false
    private var pendingAssociationConnectAfter = false
    private var connectionRequestInFlight = false
    private var lastAutoConnectAttemptAt = 0L
    private val connectionHandler = Handler(Looper.getMainLooper())

    private val permissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                renderDevices()
                synchronizeReconnectPreference()
            } else {
                statusText.text = getString(R.string.moto_headset_permission_required)
                renderPermissionPrompt()
            }
        }

    private val associationLauncher =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                // Keep the pending device until the association check and disconnect request run.
                completeAssociationForPendingDisconnect()
            } else {
                failPendingAssociation(R.string.moto_headset_association_cancelled)
            }
        }

    private val bluetoothStateReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    renderDevices()
                    if (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR) ==
                        BluetoothAdapter.STATE_ON
                    ) {
                        maybeAutoReconnect()
                    }
                }
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    connectionRequestInFlight = false
                    connectionHandler.removeCallbacksAndMessages(null)
                    renderDevices()
                }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    connectionRequestInFlight = false
                    renderDevices()
                    maybeAutoReconnect()
                }
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> renderDevices()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        restorePendingAssociationState(savedInstanceState)
        window.statusBarColor = BACKGROUND
        window.navigationBarColor = BACKGROUND
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        setContentView(buildUi())
        if (pendingAssociationDevice != null) {
            statusText.text = getString(R.string.moto_headset_association_waiting)
        }
    }

    @Suppress("DEPRECATION")
    private fun restorePendingAssociationState(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) return
        pendingAssociationDevice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            savedInstanceState.getParcelable(
                STATE_PENDING_ASSOCIATION_DEVICE,
                BluetoothDevice::class.java
            )
        } else {
            savedInstanceState.getParcelable(STATE_PENDING_ASSOCIATION_DEVICE)
        }
        pendingAssociationDisconnectAfter =
            savedInstanceState.getBoolean(STATE_PENDING_ASSOCIATION_DISCONNECT_AFTER, false)
        pendingAssociationConnectAfter =
            savedInstanceState.getBoolean(STATE_PENDING_ASSOCIATION_CONNECT_AFTER, false)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putParcelable(STATE_PENDING_ASSOCIATION_DEVICE, pendingAssociationDevice)
        outState.putBoolean(
            STATE_PENDING_ASSOCIATION_DISCONNECT_AFTER,
            pendingAssociationDisconnectAfter
        )
        outState.putBoolean(
            STATE_PENDING_ASSOCIATION_CONNECT_AFTER,
            pendingAssociationConnectAfter
        )
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        super.onStart()
        val filter = android.content.IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        }
        try {
            ContextCompat.registerReceiver(
                this,
                bluetoothStateReceiver,
                filter,
                // Bluetooth broadcasts may originate from the privileged Bluetooth process,
                // not the framework system UID. The receiver only refreshes real adapter state.
                ContextCompat.RECEIVER_EXPORTED
            )
        } catch (_: IllegalArgumentException) {
            // Already registered during a rapid lifecycle transition.
        }
        renderDevices()
        synchronizeReconnectPreference()
    }

    override fun onResume() {
        super.onResume()
        renderDevices()
        synchronizeReconnectPreference()
    }

    private fun synchronizeReconnectPreference() {
        updateAutoReconnectButton()
        if (preferences.getBoolean(KEY_AUTO_RECONNECT, false)) {
            maybeAutoReconnect()
        } else {
            // The main Open Headunit Settings menu and this screen share the same preference.
            // Stop system presence observation when the setting is disabled elsewhere.
            clearBlePresenceState()
            stopPresenceObservation()
        }
    }

    override fun onStop() {
        try {
            unregisterReceiver(bluetoothStateReceiver)
        } catch (_: IllegalArgumentException) {
            // Not registered.
        }
        super.onStop()
    }

    override fun onDestroy() {
        connectionHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setBackgroundColor(BACKGROUND)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(text(getString(R.string.moto_headset_title), 20f, skin.text, true),
            weightParams(1f))
        header.addView(button(getString(R.string.moto_headset_back)) { finish() },
            LinearLayout.LayoutParams(dp(112), dp(64)))
        root.addView(header, LinearLayout.LayoutParams(-1, dp(68)))

        statusText = text(getString(R.string.moto_headset_loading), 14f, MUTED)
        statusText.gravity = Gravity.CENTER_VERTICAL
        root.addView(statusText, LinearLayout.LayoutParams(-1, dp(48)))

        val preferredPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = panelBackground()
        }
        preferredPanel.addView(text(getString(R.string.moto_headset_preferred), 13f, MUTED, true))
        preferredText = text(getString(R.string.moto_headset_none), 16f, skin.text, true)
        preferredPanel.addView(preferredText, LinearLayout.LayoutParams(-1, dp(36)))
        root.addView(preferredPanel, LinearLayout.LayoutParams(-1, dp(76)).apply {
            bottomMargin = dp(8)
        })

        if (MotoHeadsetConnectionPolicy.supportsPresenceObservation(Build.VERSION.SDK_INT)) {
            autoReconnectButton = button(autoReconnectLabel()) {
                val enabled = preferences.getBoolean(KEY_AUTO_RECONNECT, false)
                preferences.edit().putBoolean(KEY_AUTO_RECONNECT, !enabled).apply()
                updateAutoReconnectButton()
                if (!enabled) {
                    clearBlePresenceState()
                    stopPresenceObservation()
                } else {
                    preferredDevice()?.let { ensurePresenceAssociation(it) }
                    maybeAutoReconnect()
                }
            }
            root.addView(autoReconnectButton, LinearLayout.LayoutParams(-1, dp(64)).apply {
                bottomMargin = dp(8)
            })
        }

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        actions.addView(button(getString(R.string.moto_headset_pair)) {
            openSystemBluetoothSettings()
        }, weightParams(1f, end = dp(5)))
        actions.addView(button(getString(R.string.moto_headset_refresh)) {
            renderDevices()
        }, weightParams(1f, start = dp(5)))
        root.addView(actions, LinearLayout.LayoutParams(-1, dp(68)).apply {
            bottomMargin = dp(8)
        })

        root.addView(text(getString(R.string.moto_headset_paired_devices), 14f, MUTED, true),
            LinearLayout.LayoutParams(-1, dp(32)))
        deviceList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(deviceList, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT))

        val note = text(getString(R.string.moto_headset_system_note), 12f, MUTED)
        note.gravity = Gravity.CENTER_VERTICAL
        note.minimumHeight = dp(72)
        note.setPadding(dp(4), dp(8), dp(4), dp(8))
        root.addView(note, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        })
        return ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(root, android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
            ))
        }
    }

    private fun renderPermissionPrompt() {
        if (!::deviceList.isInitialized) return
        deviceList.removeAllViews()
        deviceList.addView(
            button(getString(R.string.moto_headset_grant_permission)) {
                requestConnectPermission()
            },
            LinearLayout.LayoutParams(-1, dp(72))
        )
    }

    @SuppressLint("MissingPermission")
    private fun renderDevices() {
        if (!::statusText.isInitialized || !::preferredText.isInitialized ||
            !::deviceList.isInitialized
        ) return

        if (!hasConnectPermission()) {
            statusText.text = getString(R.string.moto_headset_permission_required)
            preferredText.text = getString(R.string.moto_headset_permission_required)
            renderPermissionPrompt()
            return
        }

        val adapter = try {
            BluetoothHelper.getBluetoothAdapter(this)
        } catch (_: Exception) {
            null
        }
        if (adapter == null) {
            statusText.text = getString(R.string.moto_headset_unavailable)
            preferredText.text = getString(R.string.moto_headset_none)
            deviceList.removeAllViews()
            return
        }

        val enabled = try {
            adapter.isEnabled
        } catch (_: SecurityException) {
            false
        }
        if (!enabled) {
            statusText.text = getString(R.string.moto_headset_bluetooth_off)
            preferredText.text = getString(R.string.moto_headset_none)
            deviceList.removeAllViews()
            updateAutoReconnectButton()
            return
        }

        val devices = BluetoothHelper.pairedDevicesOrEmpty(this)
            .sortedWith(
                compareBy<BluetoothDevice> { safeName(it).lowercase(Locale.ROOT) }
                    .thenBy { safeName(it) }
                    .thenBy { it.address }
            )
        val preferredAddress = preferences.getString(KEY_PREFERRED_ADDRESS, null)
        val preferred = devices.firstOrNull { it.address == preferredAddress }

        preferredText.text = preferred?.let { safeName(it) }
            ?: getString(R.string.moto_headset_none)
        statusText.text = getString(R.string.moto_headset_device_count, devices.size)
        updateAutoReconnectButton()

        deviceList.removeAllViews()
        if (devices.isEmpty()) {
            deviceList.addView(text(getString(R.string.moto_headset_no_devices), 14f, MUTED),
                LinearLayout.LayoutParams(-1, dp(72)))
            return
        }

        devices.forEach { device ->
            val isPreferred = device.address == preferredAddress
            val connected = try {
                BluetoothHelper.deviceConnectionState(device)
            } catch (_: Exception) {
                null
            }
            addDeviceRow(device, isPreferred, connected)
        }
    }

    @SuppressLint("MissingPermission")
    private fun addDeviceRow(device: BluetoothDevice, isPreferred: Boolean, connected: Boolean?) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = panelBackground()
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }

        val name = safeName(device)
        val title = text(name, 15f, skin.text, true)
        title.gravity = Gravity.CENTER_VERTICAL
        card.addView(title, LinearLayout.LayoutParams(-1, dp(28)))

        val state = when (connected) {
            true -> getString(R.string.moto_headset_connected)
            false -> getString(R.string.moto_headset_disconnected)
            null -> getString(R.string.moto_headset_state_unknown)
        }
        val suffix = if (isPreferred) getString(R.string.moto_headset_preferred_suffix) else ""
        val sub = text("$state$suffix", 12f, if (connected == true) ACCENT else MUTED)
        sub.gravity = Gravity.CENTER_VERTICAL
        card.addView(sub, LinearLayout.LayoutParams(-1, dp(24)))

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        controls.addView(button(
            if (isPreferred) getString(R.string.moto_headset_preferred_button)
            else getString(R.string.moto_headset_set_preferred)
        ) {
            stopPresenceObservation()
            clearBlePresenceState()
            preferences.edit()
                .putString(KEY_PREFERRED_ADDRESS, device.address)
                .putBoolean(
                    KEY_AUTO_RECONNECT,
                    MotoHeadsetConnectionPolicy.supportsPresenceObservation(Build.VERSION.SDK_INT)
                )
                .apply()
            renderDevices()
            ensurePresenceAssociation(device)
            maybeAutoReconnect()
        }, weightParams(1f, end = dp(4)))

        controls.addView(button(
            if (connected == true) getString(R.string.moto_headset_disconnect)
            else getString(R.string.moto_headset_connect),
            primary = true
        ) {
            val currentPreferred = preferences.getString(KEY_PREFERRED_ADDRESS, null)
            if (!currentPreferred.equals(device.address, ignoreCase = true)) {
                stopPresenceObservation()
                clearBlePresenceState()
                preferences.edit()
                    .putString(KEY_PREFERRED_ADDRESS, device.address)
                    // Selecting a different device from the manual connect button must not
                    // silently turn on API-36 presence monitoring. Use the dedicated toggle.
                    .putBoolean(
                        KEY_AUTO_RECONNECT,
                        MotoHeadsetConnectionPolicy.supportsDirectDeviceConnection(Build.VERSION.SDK_INT)
                    )
                    .apply()
            }
            if (connected == true) {
                preferences.edit().putBoolean(KEY_AUTO_RECONNECT, false).apply()
                clearBlePresenceState()
                stopPresenceObservation()
                requestDeviceDisconnection(device)
            } else {
                requestDeviceConnection(device, automatic = false)
            }
        }, weightParams(1f, start = dp(4)))
        card.addView(controls, LinearLayout.LayoutParams(-1, dp(64)))
        deviceList.addView(card, LinearLayout.LayoutParams(-1, dp(124)).apply {
            bottomMargin = dp(6)
        })
    }

    private fun autoReconnectLabel(): String {
        val enabled = preferences.getBoolean(KEY_AUTO_RECONNECT, false)
        val label = when {
            MotoHeadsetConnectionPolicy.supportsDirectDeviceConnection(Build.VERSION.SDK_INT) ->
                if (enabled) R.string.moto_headset_auto_reconnect_on else R.string.moto_headset_auto_reconnect_off
            else ->
                if (enabled) R.string.moto_headset_presence_on else R.string.moto_headset_presence_off
        }
        return getString(label)
    }

    private fun updateAutoReconnectButton() {
        autoReconnectButton?.text = autoReconnectLabel()
    }

    private fun clearBlePresenceState() {
        preferences.edit()
            .putBoolean(KEY_BLE_PRESENT, false)
            .putLong(KEY_BLE_PRESENCE_UPDATED, SystemClock.elapsedRealtime())
            .apply()
    }

    @SuppressLint("MissingPermission")
    private fun isAssociated(device: BluetoothDevice): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            !packageManager.hasSystemFeature(PackageManager.FEATURE_COMPANION_DEVICE_SETUP)
        ) return false
        val manager = getSystemService(CompanionDeviceManager::class.java) ?: return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                manager.myAssociations.any {
                    it.deviceMacAddress?.toString()?.equals(device.address, ignoreCase = true) == true
                }
            } else {
                manager.associations.any { it.equals(device.address, ignoreCase = true) }
            }
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun associateForDisconnect(device: BluetoothDevice) {
        beginAssociation(device, disconnectAfter = true, connectAfter = false)
    }

    private fun launchAssociationApproval(intentSender: IntentSender) {
        try {
            associationLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
        } catch (_: Exception) {
            failPendingAssociation(R.string.moto_headset_association_failed)
        }
    }

    private fun failPendingAssociation(messageResId: Int) {
        val disconnectAfterAssociation = pendingAssociationDisconnectAfter
        pendingAssociationDevice = null
        pendingAssociationDisconnectAfter = false
        pendingAssociationConnectAfter = false
        if (!disconnectAfterAssociation) {
            preferences.edit().putBoolean(KEY_AUTO_RECONNECT, false).apply()
            clearBlePresenceState()
            updateAutoReconnectButton()
        }
        statusText.text = getString(messageResId)
    }

    @SuppressLint("MissingPermission")
    private fun completeAssociationForPendingDisconnect() {
        val device = pendingAssociationDevice ?: return
        if (!isAssociated(device)) return
        // Both the system activity result and the API 33+ onAssociationCreated callback may
        // report success. Clearing the pending reference makes this operation idempotent.
        val disconnectAfterAssociation = pendingAssociationDisconnectAfter
        val connectAfterAssociation = pendingAssociationConnectAfter
        pendingAssociationDevice = null
        pendingAssociationDisconnectAfter = false
        pendingAssociationConnectAfter = false
        if (preferences.getBoolean(KEY_AUTO_RECONNECT, false)) {
            startPresenceObservation(device)
        }
        when {
            disconnectAfterAssociation -> disconnectAssociatedDevice(device)
            connectAfterAssociation -> requestDeviceConnection(device, automatic = false)
            preferences.getBoolean(KEY_AUTO_RECONNECT, false) -> maybeAutoReconnect()
        }
    }

    private fun preferredDevice(): BluetoothDevice? {
        val address = preferences.getString(KEY_PREFERRED_ADDRESS, null) ?: return null
        return try {
            BluetoothHelper.pairedDevicesOrEmpty(this).firstOrNull {
                it.address.equals(address, ignoreCase = true)
            }
        } catch (_: Exception) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    private fun ensurePresenceAssociation(device: BluetoothDevice) {
        if (!MotoHeadsetConnectionPolicy.supportsPresenceObservation(Build.VERSION.SDK_INT)) return
        if (isAssociated(device)) {
            startPresenceObservation(device)
        } else {
            beginAssociation(device, disconnectAfter = false, connectAfter = false)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startPresenceObservation(device: BluetoothDevice) {
        if (!MotoHeadsetConnectionPolicy.supportsPresenceObservation(Build.VERSION.SDK_INT) ||
            !preferences.getBoolean(KEY_AUTO_RECONNECT, false) ||
            !packageManager.hasSystemFeature(PackageManager.FEATURE_COMPANION_DEVICE_SETUP)
        ) return

        val manager = getSystemService(CompanionDeviceManager::class.java) ?: return
        try {
            val association = manager.myAssociations.firstOrNull {
                it.deviceMacAddress?.toString()?.equals(device.address, ignoreCase = true) == true
            }
            if (association == null) {
                // The user may have removed the association in Android Settings. Drop the
                // stale local marker so a later, newly approved association can be observed.
                preferences.edit()
                    .putBoolean(KEY_PRESENCE_OBSERVING, false)
                    .remove(KEY_PRESENCE_OBSERVED_ADDRESS)
                    .remove(KEY_PRESENCE_ASSOCIATION_ID)
                    .apply()
                clearBlePresenceState()
                return
            }

            val observedAddress = preferences.getString(KEY_PRESENCE_OBSERVED_ADDRESS, null)
            val previousAssociationId = preferences.getInt(KEY_PRESENCE_ASSOCIATION_ID, -1)
            val isMarkedObserving = preferences.getBoolean(KEY_PRESENCE_OBSERVING, false)
            if (MotoHeadsetPresencePolicy.isSameObservedAssociation(
                    observedAddress = observedAddress,
                    targetAddress = device.address,
                    isObserving = isMarkedObserving,
                    storedAssociationId = previousAssociationId,
                    currentAssociationId = association.id
                )
            ) return

            if (!observedAddress.isNullOrBlank() &&
                (!observedAddress.equals(device.address, ignoreCase = true) ||
                    (previousAssociationId >= 0 && previousAssociationId != association.id))
            ) {
                stopPresenceObservationForAddress(observedAddress)
            }

            val request = ObservingDevicePresenceRequest.Builder()
                .setAssociationId(association.id)
                .build()
            manager.startObservingDevicePresence(request)
            preferences.edit()
                .putString(KEY_PRESENCE_OBSERVED_ADDRESS, device.address)
                .putInt(KEY_PRESENCE_ASSOCIATION_ID, association.id)
                .putBoolean(KEY_PRESENCE_OBSERVING, true)
                .apply()
        } catch (_: SecurityException) {
            preferences.edit()
                .putBoolean(KEY_AUTO_RECONNECT, false)
                .putBoolean(KEY_PRESENCE_OBSERVING, false)
                .remove(KEY_PRESENCE_OBSERVED_ADDRESS)
                .remove(KEY_PRESENCE_ASSOCIATION_ID)
                .apply()
            clearBlePresenceState()
            updateAutoReconnectButton()
            statusText.text = getString(R.string.moto_headset_presence_permission_error)
        } catch (_: Exception) {
            preferences.edit()
                .putBoolean(KEY_PRESENCE_OBSERVING, false)
                .remove(KEY_PRESENCE_OBSERVED_ADDRESS)
                .remove(KEY_PRESENCE_ASSOCIATION_ID)
                .apply()
            clearBlePresenceState()
            statusText.text = getString(R.string.moto_headset_presence_unavailable)
        }
    }

    private fun stopPresenceObservation() {
        val observedAddress = preferences.getString(KEY_PRESENCE_OBSERVED_ADDRESS, null)
            ?: preferences.getString(KEY_PREFERRED_ADDRESS, null)
            ?: return
        stopPresenceObservationForAddress(observedAddress)
    }

    @SuppressLint("MissingPermission")
    private fun stopPresenceObservationForAddress(address: String) {
        if (!MotoHeadsetConnectionPolicy.supportsPresenceObservation(Build.VERSION.SDK_INT) ||
            !packageManager.hasSystemFeature(PackageManager.FEATURE_COMPANION_DEVICE_SETUP)
        ) return
        val manager = getSystemService(CompanionDeviceManager::class.java) ?: return
        try {
            val savedAssociationId = preferences.getInt(KEY_PRESENCE_ASSOCIATION_ID, -1)
            val association = if (savedAssociationId >= 0) {
                manager.myAssociations.firstOrNull { association ->
                    association.id == savedAssociationId &&
                        association.deviceMacAddress?.toString()
                            ?.equals(address, ignoreCase = true) == true
                }
            } else {
                // Older installs predate the persisted association ID; resolve once by address.
                manager.myAssociations.firstOrNull {
                    it.deviceMacAddress?.toString()?.equals(address, ignoreCase = true) == true
                }
            } ?: run {
                // The exact association is no longer present. Android removes its observer with
                // the association, so clear the stale local marker without touching another device.
                preferences.edit()
                    .putBoolean(KEY_PRESENCE_OBSERVING, false)
                    .remove(KEY_PRESENCE_OBSERVED_ADDRESS)
                    .remove(KEY_PRESENCE_ASSOCIATION_ID)
                    .apply()
                clearBlePresenceState()
                return
            }
            manager.stopObservingDevicePresence(
                ObservingDevicePresenceRequest.Builder().setAssociationId(association.id).build()
            )
            preferences.edit()
                .putBoolean(KEY_PRESENCE_OBSERVING, false)
                .remove(KEY_PRESENCE_OBSERVED_ADDRESS)
                .remove(KEY_PRESENCE_ASSOCIATION_ID)
                .apply()
            clearBlePresenceState()
        } catch (_: Exception) {
            // Disabling reconnect must never block the manual headset controls.
        }
    }

    @SuppressLint("MissingPermission")
    private fun beginAssociation(
        device: BluetoothDevice,
        disconnectAfter: Boolean,
        connectAfter: Boolean
    ) {
        if (isAssociated(device)) {
            if (preferences.getBoolean(KEY_AUTO_RECONNECT, false)) startPresenceObservation(device)
            when {
                disconnectAfter -> disconnectAssociatedDevice(device)
                connectAfter -> requestDeviceConnection(device, automatic = false)
            }
            return
        }
        if (pendingAssociationDevice != null) return
        associateDeviceForMoto(device, disconnectAfter, connectAfter)
    }

    @SuppressLint("MissingPermission")
    private fun associateDeviceForMoto(
        device: BluetoothDevice,
        disconnectAfter: Boolean,
        connectAfter: Boolean
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            !packageManager.hasSystemFeature(PackageManager.FEATURE_COMPANION_DEVICE_SETUP)
        ) {
            statusText.text = getString(R.string.moto_headset_association_unavailable)
            if (!disconnectAfter) {
                preferences.edit().putBoolean(KEY_AUTO_RECONNECT, false).apply()
                updateAutoReconnectButton()
                if (connectAfter) openSystemBluetoothSettings()
            } else {
                openSystemBluetoothSettings()
            }
            return
        }
        val manager = getSystemService(CompanionDeviceManager::class.java) ?: run {
            statusText.text = getString(R.string.moto_headset_association_unavailable)
            if (!disconnectAfter) {
                preferences.edit().putBoolean(KEY_AUTO_RECONNECT, false).apply()
                updateAutoReconnectButton()
                if (connectAfter) openSystemBluetoothSettings()
            } else {
                openSystemBluetoothSettings()
            }
            return
        }
        try {
            val filter = BluetoothDeviceFilter.Builder().setAddress(device.address).build()
            val request = AssociationRequest.Builder()
                .addDeviceFilter(filter)
                .setSingleDevice(true)
                .build()
            pendingAssociationDevice = device
            pendingAssociationDisconnectAfter = disconnectAfter
            pendingAssociationConnectAfter = connectAfter
            statusText.text = getString(R.string.moto_headset_association_waiting)
            manager.associate(request, object : CompanionDeviceManager.Callback() {
                override fun onDeviceFound(chooserLauncher: IntentSender) {
                    launchAssociationApproval(chooserLauncher)
                }

                override fun onAssociationPending(intentSender: IntentSender) {
                    launchAssociationApproval(intentSender)
                }

                override fun onAssociationCreated(associationInfo: android.companion.AssociationInfo) {
                    completeAssociationForPendingDisconnect()
                }

                override fun onFailure(error: CharSequence?) {
                    failPendingAssociation(R.string.moto_headset_association_failed)
                }
            }, Handler(Looper.getMainLooper()))
        } catch (_: Exception) {
            failPendingAssociation(R.string.moto_headset_association_failed)
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestDeviceConnection(device: BluetoothDevice, automatic: Boolean) {
        if (!MotoHeadsetConnectionPolicy.supportsDirectDeviceConnection(Build.VERSION.SDK_INT)) {
            if (!automatic) {
                statusText.text = getString(R.string.moto_headset_system_connection_handoff)
                openSystemBluetoothSettings()
            }
            return
        }
        // Public BluetoothDevice.connect() is restricted to devices associated with this app
        // (unless the app is privileged). Obtain the user-approved companion association first.
        if (!isAssociated(device)) {
            if (!automatic) statusText.text = getString(R.string.moto_headset_association_waiting)
            beginAssociation(device, disconnectAfter = false, connectAfter = !automatic)
            return
        }
        if (preferences.getBoolean(KEY_AUTO_RECONNECT, false)) {
            startPresenceObservation(device)
        }
        invokeApi37DeviceMethod(device, "connect", automatic)
    }

    @SuppressLint("MissingPermission")
    private fun requestDeviceDisconnection(device: BluetoothDevice) {
        if (!MotoHeadsetConnectionPolicy.supportsDirectDeviceConnection(Build.VERSION.SDK_INT)) {
            statusText.text = getString(R.string.moto_headset_system_connection_handoff)
            openSystemBluetoothSettings()
            return
        }
        if (isAssociated(device)) {
            disconnectAssociatedDevice(device)
        } else {
            // Android 17's public disconnect() is restricted to privileged apps or to apps
            // associated with the selected companion device. Connecting does not need this step.
            associateForDisconnect(device)
        }
    }

    @SuppressLint("MissingPermission")
    private fun disconnectAssociatedDevice(device: BluetoothDevice) {
        if (!isAssociated(device)) {
            statusText.text = getString(R.string.moto_headset_association_required)
            return
        }
        invokeApi37DeviceMethod(device, "disconnect", automatic = false)
    }

    @SuppressLint("MissingPermission")
    private fun invokeApi37DeviceMethod(
        device: BluetoothDevice,
        methodName: String,
        automatic: Boolean
    ) {
        if (connectionRequestInFlight && automatic) return
        // Start the shared cooldown before invoking Android. A failed or throwing connect()
        // call must not be retried immediately by the next BLE/ACL presence event.
        val automaticAttemptAt = if (automatic && methodName == "connect") {
            SystemClock.elapsedRealtime().also { attemptedAt ->
                lastAutoConnectAttemptAt = attemptedAt
                preferences.edit().putLong(KEY_LAST_AUTO_ATTEMPT, attemptedAt).apply()
            }
        } else {
            null
        }
        try {
            val result = BluetoothDevice::class.java.getMethod(methodName).invoke(device) as? Int
            if (result == 0) {
                connectionRequestInFlight = true
                if (automaticAttemptAt != null) {
                    lastAutoConnectAttemptAt = automaticAttemptAt
                }
                statusText.text = getString(
                    if (methodName == "connect") R.string.moto_headset_connect_requested
                    else R.string.moto_headset_disconnect_requested
                )
                connectionHandler.removeCallbacksAndMessages(null)
                connectionHandler.postDelayed({
                    connectionRequestInFlight = false
                    renderDevices()
                }, CONNECTION_REQUEST_TIMEOUT_MS)
            } else {
                statusText.text = getString(R.string.moto_headset_connection_request_failed)
                connectionRequestInFlight = false
                if (!automatic) openSystemBluetoothSettings()
            }
        } catch (_: Exception) {
            statusText.text = getString(R.string.moto_headset_connection_request_failed)
            connectionRequestInFlight = false
            if (!automatic) openSystemBluetoothSettings()
        }
    }

    @SuppressLint("MissingPermission")
    private fun maybeAutoReconnect() {
        if (!MotoHeadsetConnectionPolicy.supportsPresenceObservation(Build.VERSION.SDK_INT) ||
            !preferences.getBoolean(KEY_AUTO_RECONNECT, false) ||
            !hasConnectPermission()
        ) return
        val device = preferredDevice() ?: return
        if (!isAssociated(device)) {
            ensurePresenceAssociation(device)
            return
        }
        startPresenceObservation(device)

        // Android 16 provides BLE range events for cockpit status, but no direct public
        // BluetoothDevice.connect() call. The actual automatic reconnect is Android 17+ only.
        if (!MotoHeadsetConnectionPolicy.supportsDirectDeviceConnection(Build.VERSION.SDK_INT) ||
            connectionRequestInFlight
        ) return
        // Do not interpret an unavailable Bluetooth state as disconnected: automatic
        // reconnect must fail closed rather than risk a duplicate connect request.
        val isConnected = try {
            BluetoothHelper.deviceConnectionState(device)
        } catch (_: Exception) {
            null
        } ?: return
        if (isConnected) return
        val now = SystemClock.elapsedRealtime()
        val previous = preferences.getLong(KEY_LAST_AUTO_ATTEMPT, lastAutoConnectAttemptAt)
        if (!MotoHeadsetConnectionPolicy.shouldAttemptAutoReconnect(
                apiLevel = Build.VERSION.SDK_INT,
                enabled = preferences.getBoolean(KEY_AUTO_RECONNECT, false),
                hasConnectPermission = hasConnectPermission(),
                isAssociated = true,
                isConnected = isConnected,
                nowElapsedMillis = now,
                lastAttemptElapsedMillis = previous
            )
        ) return
        requestDeviceConnection(device, automatic = true)
    }

    private fun safeName(device: BluetoothDevice): String = try {
        device.name?.takeIf { it.isNotBlank() } ?: getString(R.string.moto_headset_unknown_name)
    } catch (_: SecurityException) {
        getString(R.string.moto_headset_unknown_name)
    }

    private fun hasConnectPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED

    private fun requestConnectPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissionRequest.launch(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            renderDevices()
        }
    }

    private fun openSystemBluetoothSettings() {
        try {
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun button(label: String, primary: Boolean = false, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(if (primary) skin.accentText else skin.text)
            minHeight = dp(64)
            isClickable = true
            isFocusable = true
            background = skin.controlBackground(
                this@MotoHeadsetActivity,
                fillColor = if (primary) skin.accent else PANEL,
                cornerRadiusDp = 12f
            )
            contentDescription = label
            setOnClickListener { action() }
        }

    private fun text(label: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = label
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun panelBackground() = GradientDrawable().apply {
        setColor(PANEL)
        cornerRadius = dp(14).toFloat()
        setStroke(dp(1), BORDER)
    }

    private fun weightParams(weight: Float, start: Int = 0, end: Int = 0) =
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, weight).apply {
            marginStart = start
            marginEnd = end
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val STATE_PENDING_ASSOCIATION_DEVICE = "pending_association_device"
        private const val STATE_PENDING_ASSOCIATION_DISCONNECT_AFTER = "pending_association_disconnect_after"
        private const val STATE_PENDING_ASSOCIATION_CONNECT_AFTER = "pending_association_connect_after"
        private const val PREFS_NAME = "moto_helmet_settings"
        private const val KEY_PREFERRED_ADDRESS = "preferred_address"
        private const val KEY_AUTO_RECONNECT = "auto_reconnect"
        private const val KEY_PRESENCE_OBSERVING = "presence_observing"
        private const val KEY_PRESENCE_OBSERVED_ADDRESS = "presence_observed_address"
        private const val KEY_PRESENCE_ASSOCIATION_ID = "presence_observed_association_id"
        private const val KEY_LAST_AUTO_ATTEMPT = "last_auto_attempt_elapsed"
        private const val KEY_BLE_PRESENT = "preferred_ble_present"
        private const val KEY_BLE_PRESENCE_UPDATED = "preferred_ble_presence_updated_elapsed"
        private const val CONNECTION_REQUEST_TIMEOUT_MS = 15_000L
    }
}
