package com.andrerinas.openheadunit.utils

import androidx.annotation.StringRes
import com.andrerinas.openheadunit.R

/** Moto-only Settings labels for Android 16+ Companion Device presence monitoring. */
object MotoHeadsetSettingsControl {
    fun isAvailable(): Boolean = true

    @StringRes
    val nameRes: Int = R.string.moto_settings_headset_auto_reconnect

    @StringRes
    val summaryRes: Int = R.string.moto_settings_headset_auto_reconnect_summary

    @StringRes
    val helpRes: Int = R.string.moto_settings_headset_auto_reconnect_help

    @StringRes
    val skinHelpRes: Int = R.string.moto_skin_help

    @StringRes
    val speedUnitHelpRes: Int = R.string.moto_speed_unit_help

    @StringRes
    val distanceUnitHelpRes: Int = R.string.moto_distance_unit_help
}
