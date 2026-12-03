package com.commanda.lite.service

import android.annotation.SuppressLint
import android.content.Context
import android.os.PowerManager

/**
 * Holds a partial CPU WakeLock so active agy sessions continue while screen is off.
 */
class WakeLockHolder(context: Context) {

    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private var wakeLock: PowerManager.WakeLock? = null

    fun isHeld(): Boolean = wakeLock?.isHeld == true

    @SuppressLint("WakelockTimeout")
    fun acquire() {
        if (wakeLock == null) {
            wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "commanda-lite:session-wakelock"
            ).apply {
                setReferenceCounted(false)
            }
        }
        if (wakeLock?.isHeld == false) {
            wakeLock?.acquire()
        }
    }

    fun release() {
        if (wakeLock?.isHeld == true) {
            wakeLock?.release()
        }
    }

    fun toggle(): Boolean {
        if (isHeld()) {
            release()
        } else {
            acquire()
        }
        return isHeld()
    }
}
