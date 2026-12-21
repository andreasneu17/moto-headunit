package com.andrerinas.openheadunit.utils

import androidx.annotation.StringRes

/** The Moto companion-presence option is not part of this distribution flavour. */
object MotoHeadsetSettingsControl {
    fun isAvailable(): Boolean = false

    @StringRes
    val nameRes: Int = 0

    @StringRes
    val summaryRes: Int = 0

    @StringRes
    val helpRes: Int = 0

    @StringRes
    val skinHelpRes: Int = 0

    @StringRes
    val speedUnitHelpRes: Int = 0

    @StringRes
    val distanceUnitHelpRes: Int = 0
}
