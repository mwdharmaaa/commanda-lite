package com.commanda.lite.service

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.system.Os
import android.system.OsConstants
import android.util.Log
import com.commanda.lite.domain.runtime.RuntimeInstaller
import com.commanda.lite.domain.session.ProfileManager
import com.commanda.lite.domain.session.SessionEnvironmentBuilder
import com.commanda.lite.domain.session.SessionProfile
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import java.io.File

/**
 * Enforces the Single Active Session policy over Termux TerminalSession.
 */
class SessionController(
    private val context: Context,
    private val runtimeInstaller: RuntimeInstaller,
    private val profileManager: ProfileManager,
    private val onStateChanged: () -> Unit
) {

    interface UiCallbacks {
        fun onTextChanged(session: TerminalSession)
        fun onTitleChanged(session: TerminalSession)
        fun onSessionFinished(session: TerminalSession)
        fun onSessionSwitched(session: TerminalSession, profile: SessionProfile)
    }

    var uiCallbacks: UiCallbacks? = null
    var activeSession: TerminalSession? = null
        private set
    var activeProfile: SessionProfile? = null
        private set

    fun startOrAttachDefault(): TerminalSession {
        val existing = activeSession
        val profile = activeProfile ?: profileManager.ensureDefaultProfile()
        if (existing != null && existing.isRunning) {
            return existing
        }
        return switchProfile(profile)
    }

    fun switchProfile(profile: SessionProfile): TerminalSession {
        terminateCurrentSession()
        activeProfile = profile

        val bash = runtimeInstaller.bashBinary
        val shellPath = if (bash.isFile && bash.canExecute()) bash.absolutePath else "/system/bin/sh"
        val args = if (shellPath.endsWith("bash")) arrayOf("-bash", "--login") else arrayOf("-sh")
        val env = SessionEnvironmentBuilder(runtimeInstaller.usrDir, runtimeInstaller.tmpDir).build(profile)
        val cwd = profile.workspaceDir.also { if (!it.isDirectory) it.mkdirs() }.absolutePath

        val session = TerminalSession(
            shellPath,
            cwd,
            args,
            env,
            TRANSCRIPT_ROWS,
            sessionClient
        ).apply {
            mSessionName = profile.id
        }

        activeSession = session
        uiCallbacks?.onSessionSwitched(session, profile)
        onStateChanged()
        return session
    }

    fun restartActiveSession(): TerminalSession? {
        val profile = activeProfile ?: return null
        return switchProfile(profile)
    }

    fun terminateCurrentSession() {
        val current = activeSession ?: return
        val pid = current.pid
        if (pid > 0 && current.isRunning) {
            runCatching { Os.kill(-pid, OsConstants.SIGTERM) }
        }
        current.finishIfRunning()
        activeSession = null
        onStateChanged()
    }

    fun sendInput(text: String) {
        val session = activeSession ?: return
        if (session.isRunning) {
            session.write(text)
        }
    }

    fun launchAgy() {
        sendInput("agy\n")
    }

    private val sessionClient = object : TerminalSessionClient {
        override fun onTextChanged(changedSession: TerminalSession) {
            uiCallbacks?.onTextChanged(changedSession)
        }

        override fun onTitleChanged(changedSession: TerminalSession) {
            uiCallbacks?.onTitleChanged(changedSession)
        }

        override fun onSessionFinished(finishedSession: TerminalSession) {
            uiCallbacks?.onSessionFinished(finishedSession)
            onStateChanged()
        }

        override fun onCopyTextToClipboard(session: TerminalSession, text: String) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("Commanda Terminal", text))
        }

        override fun onPasteTextFromClipboard(session: TerminalSession) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val text = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
            if (!text.isNullOrEmpty() && session.isRunning) {
                session.write(text)
            }
        }

        override fun onBell(session: TerminalSession) = Unit
        override fun onColorsChanged(session: TerminalSession) = Unit
        override fun onTerminalCursorStateChange(state: Boolean) = Unit
        override fun getTerminalCursorStyle(): Int? = null
        override fun logError(tag: String, message: String) { Log.e(tag, message) }
        override fun logWarn(tag: String, message: String) { Log.w(tag, message) }
        override fun logInfo(tag: String, message: String) { Log.i(tag, message) }
        override fun logDebug(tag: String, message: String) { Log.d(tag, message) }
        override fun logVerbose(tag: String, message: String) { Log.v(tag, message) }
        override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) {
            Log.e(tag, message, e)
        }
        override fun logStackTrace(tag: String, e: Exception) {
            Log.e(tag, "Terminal error", e)
        }
    }

    companion object {
        private const val TRANSCRIPT_ROWS = 2000
    }
}
