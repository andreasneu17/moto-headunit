package com.andrerinas.openheadunit.utils

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import com.andrerinas.openheadunit.R
import com.andrerinas.openheadunit.moto.media.MotoMediaPlayerActivity
import com.andrerinas.openheadunit.moto.radio.MotoRadioActivity
import com.andrerinas.openheadunit.moto.bluetooth.MotoHeadsetActivity

/** Moto-only Settings controls and labels for the Moto distribution flavour. */
object MotoHeadsetSettingsControl {
    fun isAvailable(): Boolean = true

    fun openMusicPlayer(context: Context) {
        context.startActivity(Intent(context, MotoMediaPlayerActivity::class.java))
    }

    fun openInternetRadio(context: Context) {
        context.startActivity(Intent(context, MotoRadioActivity::class.java))
    }

    fun openHeadsetManager(context: Context) {
        context.startActivity(Intent(context, MotoHeadsetActivity::class.java))
    }

    @StringRes val nameRes: Int = R.string.moto_settings_headset_auto_reconnect
    @StringRes val summaryRes: Int = R.string.moto_settings_headset_auto_reconnect_summary
    @StringRes val helpRes: Int = R.string.moto_settings_headset_auto_reconnect_help
    @StringRes val skinHelpRes: Int = R.string.moto_skin_help
    @StringRes val speedUnitHelpRes: Int = R.string.moto_speed_unit_help
    @StringRes val distanceUnitHelpRes: Int = R.string.moto_distance_unit_help
}
