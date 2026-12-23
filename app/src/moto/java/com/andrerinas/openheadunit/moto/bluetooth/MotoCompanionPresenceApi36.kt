package com.andrerinas.openheadunit.moto.bluetooth

import android.companion.CompanionDeviceManager
import android.companion.ObservingDevicePresenceRequest
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * Keeps API 36 companion presence types out of MotoHeadsetActivity's class references.
 * Callers must check the SDK level before invoking these methods.
 */
@RequiresApi(Build.VERSION_CODES.BAKLAVA)
internal object MotoCompanionPresenceApi36 {
    fun startObserving(manager: CompanionDeviceManager, associationId: Int) {
        val request = ObservingDevicePresenceRequest.Builder()
            .setAssociationId(associationId)
            .build()
        manager.startObservingDevicePresence(request)
    }

    fun stopObserving(manager: CompanionDeviceManager, associationId: Int) {
        val request = ObservingDevicePresenceRequest.Builder()
            .setAssociationId(associationId)
            .build()
        manager.stopObservingDevicePresence(request)
    }
}
