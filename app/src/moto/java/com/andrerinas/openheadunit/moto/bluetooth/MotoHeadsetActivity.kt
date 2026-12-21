package com.andrerinas.openheadunit.moto.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.andrerinas.openheadunit.R
import com.andrerinas.openheadunit.utils.BluetoothHelper

/** Bluetooth helmet/intercom device manager that delegates connection operations to Android. */
class MotoHeadsetActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var preferredText: TextView
    private lateinit var deviceList: LinearLayout

    private val preferences by lazy {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
    }

    private val permissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) renderDevices() else {
                statusText.text = getString(R.string.moto_headset_permission_required)
                renderPermissionPrompt()
            }
        }

    private val bluetoothStateReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED,
                BluetoothDevice.ACTION_ACL_CONNECTED,
                BluetoothDevice.ACTION_ACL_DISCONNECTED,
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> renderDevices()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(8, 13, 18)
        window.navigationBarColor = Color.rgb(8, 13, 18)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        setContentView(buildUi())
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
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        } catch (_: IllegalArgumentException) {
            // Already registered during a rapid lifecycle transition.
        }
        renderDevices()
    }

    override fun onResume() {
        super.onResume()
        renderDevices()
    }

    override fun onStop() {
        try {
            unregisterReceiver(bluetoothStateReceiver)
        } catch (_: IllegalArgumentException) {
            // Not registered.
        }
        super.onStop()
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
        header.addView(text(getString(R.string.moto_headset_title), 20f, Color.WHITE, true),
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
        preferredText = text(getString(R.string.moto_headset_none), 16f, Color.WHITE, true)
        preferredPanel.addView(preferredText, LinearLayout.LayoutParams(-1, dp(36)))
        root.addView(preferredPanel, LinearLayout.LayoutParams(-1, dp(76)).apply {
            bottomMargin = dp(8)
        })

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
        val scroll = ScrollView(this).apply {
            isFillViewport = false
            clipToPadding = false
        }
        deviceList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(deviceList)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val note = text(getString(R.string.moto_headset_system_note), 12f, MUTED)
        note.gravity = Gravity.CENTER_VERTICAL
        root.addView(note, LinearLayout.LayoutParams(-1, dp(72)))
        return root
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

        @SuppressLint("MissingPermission")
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
            return
        }

        @SuppressLint("MissingPermission")
        val devices = BluetoothHelper.pairedDevicesOrEmpty(this)
            .sortedBy { safeName(it).lowercase() }
        val preferredAddress = preferences.getString(KEY_PREFERRED_ADDRESS, null)
        val preferred = devices.firstOrNull { it.address == preferredAddress }

        preferredText.text = preferred?.let { safeName(it) }
            ?: getString(R.string.moto_headset_none)
        statusText.text = getString(R.string.moto_headset_device_count, devices.size)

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
        val title = text(name, 15f, Color.WHITE, true)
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
            preferences.edit().putString(KEY_PREFERRED_ADDRESS, device.address).apply()
            renderDevices()
        }, weightParams(1f, end = dp(4)))

        controls.addView(button(
            if (connected == true) getString(R.string.moto_headset_disconnect)
            else getString(R.string.moto_headset_connect)
        ) {
            preferences.edit().putString(KEY_PREFERRED_ADDRESS, device.address).apply()
            openSystemBluetoothSettings()
        }, weightParams(1f, start = dp(4)))
        card.addView(controls, LinearLayout.LayoutParams(-1, dp(64)))
        deviceList.addView(card, LinearLayout.LayoutParams(-1, dp(124)).apply {
            bottomMargin = dp(6)
        })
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

    private fun button(label: String, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            minHeight = dp(64)
            isClickable = true
            isFocusable = true
            background = GradientDrawable().apply {
                setColor(PANEL)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), BORDER)
            }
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
        private const val PREFS_NAME = "moto_helmet_settings"
        private const val KEY_PREFERRED_ADDRESS = "preferred_address"
        private val BACKGROUND = Color.rgb(8, 13, 18)
        private val PANEL = Color.rgb(21, 32, 43)
        private val BORDER = Color.rgb(64, 82, 98)
        private val MUTED = Color.rgb(164, 179, 191)
        private val ACCENT = Color.rgb(255, 194, 71)
    }
}
