package com.commanda.lite.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import com.commanda.lite.domain.runtime.RuntimeInstaller
import com.commanda.lite.domain.session.ProfileManager
import java.io.File

/**
 * Foreground Service keeping the active PTY session and optional CPU WakeLock alive.
 */
class CommandaSessionService : Service() {

    inner class LocalBinder : Binder() {
        fun getService(): CommandaSessionService = this@CommandaSessionService
    }

    private val binder = LocalBinder()
    lateinit var runtimeInstaller: RuntimeInstaller
        private set
    lateinit var profileManager: ProfileManager
        private set
    lateinit var sessionController: SessionController
        private set
    lateinit var wakeLockHolder: WakeLockHolder
        private set

    var onServiceTerminated: (() -> Unit)? = null

    override fun onCreate() {
        super.onCreate()
        runtimeInstaller = RuntimeInstaller(filesDir)
        profileManager = ProfileManager(File(filesDir, "sessions"))
        wakeLockHolder = WakeLockHolder(this)
        sessionController = SessionController(
            context = this,
            runtimeInstaller = runtimeInstaller,
            profileManager = profileManager,
            onStateChanged = ::refreshNotification
        )
        startForeground(
            SessionNotificationFactory.NOTIFICATION_ID,
            SessionNotificationFactory.build(
                context = this,
                profileId = ProfileManager.DEFAULT_PROFILE_ID,
                isRunning = false,
                wakeLockActive = false
            )
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_WAKELOCK -> {
                wakeLockHolder.toggle()
                refreshNotification()
            }
            ACTION_EXIT -> {
                shutdownService()
            }
            else -> refreshNotification()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        sessionController.terminateCurrentSession()
        wakeLockHolder.release()
        super.onDestroy()
    }

    fun toggleWakeLock(): Boolean {
        val held = wakeLockHolder.toggle()
        refreshNotification()
        return held
    }

    fun isWakeLockActive(): Boolean = wakeLockHolder.isHeld()

    fun refreshNotification() {
        val profileId = sessionController.activeProfile?.id ?: ProfileManager.DEFAULT_PROFILE_ID
        val isRunning = sessionController.activeSession?.isRunning == true
        val notification = SessionNotificationFactory.build(
            context = this,
            profileId = profileId,
            isRunning = isRunning,
            wakeLockActive = wakeLockHolder.isHeld()
        )
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(SessionNotificationFactory.NOTIFICATION_ID, notification)
    }

    private fun shutdownService() {
        sessionController.terminateCurrentSession()
        wakeLockHolder.release()
        onServiceTerminated?.invoke()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        const val ACTION_TOGGLE_WAKELOCK = "com.commanda.lite.ACTION_TOGGLE_WAKELOCK"
        const val ACTION_EXIT = "com.commanda.lite.ACTION_EXIT"
    }
}
