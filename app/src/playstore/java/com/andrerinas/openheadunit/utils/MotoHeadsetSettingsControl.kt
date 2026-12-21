package com.andrerinas.openheadunit.utils

import android.content.Context
import androidx.annotation.StringRes

/** Moto-only Settings controls are absent from the Play Store distribution flavour. */
object MotoHeadsetSettingsControl {
    fun isAvailable(): Boolean = false

    fun openMusicPlayer(context: Context) = Unit
    fun openInternetRadio(context: Context) = Unit
    fun openHeadsetManager(context: Context) = Unit

    @StringRes val nameRes: Int = 0
    @StringRes val summaryRes: Int = 0
    @StringRes val helpRes: Int = 0
    @StringRes val skinHelpRes: Int = 0
    @StringRes val speedUnitHelpRes: Int = 0
    @StringRes val distanceUnitHelpRes: Int = 0
}
