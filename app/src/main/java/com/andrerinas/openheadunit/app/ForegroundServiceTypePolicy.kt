package com.andrerinas.openheadunit.app

import android.content.pm.ServiceInfo
import android.os.Build

/**
 * Which foreground-service types this service claims, and when.
 *
 * The microphone type cannot be claimed at service start. Since Android 14 it is a while-in-use
 * type, so holding the permission is necessary and not sufficient: a service started from the
 * background is refused with "the app must be in the eligible state/exemptions" even with
 * RECORD_AUDIO granted, and this service starts from boot, USB and Bluetooth receivers. Measured on
 * a background Bluetooth auto-start, five times out of five.
 *
 * So the start claims [baseTypeMask], which holds no while-in-use type and cannot be refused, and
 * the microphone is added by [withMicrophone] at the moment capture actually opens - by then the
 * projection is on screen and the app is eligible. It is dropped again when capture stops, so the
 * type is held only while it is true.
 */
object ForegroundServiceTypePolicy {

    /**
     * What to claim when the service starts, from any caller and any process state.
     *
     * @param sdkInt the running platform level.
     * @return the mask for startForeground, or 0 before Android Q, where the call takes no types.
     */
    fun baseTypeMask(sdkInt: Int): Int {
        if (sdkInt < Build.VERSION_CODES.Q) return 0

        return ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
    }

    /**
     * Add media playback only while projection audio is actually playing. In particular, keeping
     * this type out of the initial mask allows Android 15+ boot receivers to start the service.
     */
    fun withMediaPlayback(sdkInt: Int, mediaPlaybackActive: Boolean): Int {
        val base = baseTypeMask(sdkInt)
        if (base == 0 || !mediaPlaybackActive) return base
        return base or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
    }

    /**
     * What to claim while the microphone is open, preserving the current playback type.
     *
     * @param sdkInt the running platform level.
     * @param recordAudioGranted whether RECORD_AUDIO is held right now.
     * @param headUnitMicEnabled the user's microphone setting.
     * @param mediaPlaybackActive whether projection audio is currently playing.
     * @return base types plus currently active media and microphone types.
     */
    fun withMicrophone(
        sdkInt: Int,
        recordAudioGranted: Boolean,
        headUnitMicEnabled: Boolean,
        mediaPlaybackActive: Boolean = false,
    ): Int {
        val base = withMediaPlayback(sdkInt, mediaPlaybackActive)
        if (base == 0 || !recordAudioGranted || !headUnitMicEnabled) return base
        return base or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
    }
}
