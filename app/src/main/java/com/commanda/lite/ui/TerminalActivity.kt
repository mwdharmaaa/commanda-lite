package com.commanda.lite.ui

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.util.TypedValue
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.commanda.lite.R
import com.commanda.lite.databinding.ActivityTerminalBinding
import com.commanda.lite.domain.session.SessionProfile
import com.commanda.lite.service.CommandaSessionService
import com.commanda.lite.service.SessionController
import com.termux.terminal.TerminalSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * Main terminal activity hosting Termux TerminalView, extra-keys bar, and setup overlay.
 */
class TerminalActivity : AppCompatActivity() {

    private lateinit var binding: ActivityTerminalBinding
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var extraKeysController: ExtraKeysBarController
    private lateinit var setupController: SetupOverlayController

    private var sessionService: CommandaSessionService? = null
    private var isBound = false
    private var fontSizeSp = 13f

    private val pickBootstrapLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val installer = sessionService?.runtimeInstaller ?: return@registerForActivityResult
        if (uri != null) setupController.handleBootstrapZipSelected(installer, uri)
    }

    private val pickAgyLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val installer = sessionService?.runtimeInstaller ?: return@registerForActivityResult
        if (uri != null) setupController.handleAgyTarGzSelected(installer, uri)
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Notification visibility handled gracefully by system */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTerminalBinding.inflate(layoutInflater)
        setContentView(binding.root)

        requestNotificationPermissionIfNeeded()
        configureTerminalView()
        configureSetupOverlay()
        bindTopBarActions()

        val serviceIntent = Intent(this, CommandaSessionService::class.java)
        ContextCompat.startForegroundService(this, serviceIntent)
        bindService(serviceIntent, serviceConnection, Context.BIND_AUTO_CREATE)
    }

    override fun onDestroy() {
        sessionService?.sessionController?.uiCallbacks = null
        if (isBound) {
            unbindService(serviceConnection)
            isBound = false
        }
        uiScope.cancel()
        super.onDestroy()
    }

    private fun configureTerminalView() {
        extraKeysController = ExtraKeysBarController(
            context = this,
            container = binding.extraKeysContainer,
            onSendInput = { text -> sessionService?.sessionController?.sendInput(text) }
        ).apply { setup() }

        applyTerminalTextSize(fontSizeSp)
        binding.terminalView.setTypeface(Typeface.MONOSPACE)
        binding.terminalView.setTerminalViewClient(
            TerminalViewClientAdapter(
                context = this,
                terminalView = binding.terminalView,
                extraKeysBar = extraKeysController,
                onFontSizeChange = { scale ->
                    fontSizeSp = (fontSizeSp * scale).coerceIn(9f, 24f)
                    applyTerminalTextSize(fontSizeSp)
                }
            )
        )
    }

    private fun configureSetupOverlay() {
        setupController = SetupOverlayController(
            context = this,
            scope = uiScope,
            overlay = binding.setupOverlay,
            progressBar = binding.setupProgress,
            statusText = binding.tvSetupStatus,
            downloadButton = binding.btnDownloadRuntime,
            importBootstrapButton = binding.btnImportBootstrap,
            importAgyButton = binding.btnImportAgy,
            onPickBootstrapZip = { pickBootstrapLauncher.launch(arrayOf("application/zip", "*/*")) },
            onPickAgyTarGz = { pickAgyLauncher.launch(arrayOf("application/gzip", "application/x-gzip", "*/*")) },
            onRuntimeReady = { attachOrStartDefaultSession() }
        )
    }

    private fun bindTopBarActions() {
        binding.btnProfileSwitcher.setOnClickListener {
            val service = sessionService ?: return@setOnClickListener
            ProfileDialogs.showProfileSwitcher(
                context = this,
                profileManager = service.profileManager,
                activeProfileId = service.sessionController.activeProfile?.id,
                onSelect = { profile -> service.sessionController.switchProfile(profile) },
                onCreateNew = { openCreateProfileDialog() }
            )
        }

        binding.btnNewProfile.setOnClickListener { openCreateProfileDialog() }

        binding.btnRunAgy.setOnClickListener {
            sessionService?.sessionController?.launchAgy()
        }

        binding.btnWakeLock.setOnClickListener {
            val held = sessionService?.toggleWakeLock() ?: false
            updateWakeLockIcon(held)
            Toast.makeText(
                this,
                if (held) "WakeLock enabled for screen-off execution" else "WakeLock disabled",
                Toast.LENGTH_SHORT
            ).show()
        }

        binding.btnSessionMenu.setOnClickListener { anchor ->
            val popup = PopupMenu(this, anchor)
            popup.menu.add(0, 1, 0, getString(R.string.restart_session))
            popup.menu.add(0, 2, 1, getString(R.string.kill_session))
            popup.menu.add(0, 3, 2, getString(R.string.battery_unrestricted))
            popup.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    1 -> sessionService?.sessionController?.restartActiveSession()
                    2 -> sessionService?.sessionController?.terminateCurrentSession()
                    3 -> ProfileDialogs.openBatteryOptimizationSettings(this)
                }
                true
            }
            popup.show()
        }
    }

    private fun openCreateProfileDialog() {
        val service = sessionService ?: return
        ProfileDialogs.showCreateProfileDialog(this, service.profileManager) { profile ->
            service.sessionController.switchProfile(profile)
        }
    }

    private fun attachOrStartDefaultSession() {
        val service = sessionService ?: return
        val session = service.sessionController.startOrAttachDefault()
        binding.terminalView.attachSession(session)
        binding.tvActiveProfile.text = service.sessionController.activeProfile?.id ?: "session-1"
        updateStatusDot(session.isRunning)
        updateWakeLockIcon(service.isWakeLockActive())
    }

    private fun applyTerminalTextSize(sp: Float) {
        val px = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            sp,
            resources.displayMetrics
        ).toInt()
        binding.terminalView.setTextSize(px)
    }

    private fun updateWakeLockIcon(active: Boolean) {
        val tintRes = if (active) R.color.accent_active else R.color.text_secondary
        binding.btnWakeLock.setColorFilter(ContextCompat.getColor(this, tintRes))
    }

    private fun updateStatusDot(running: Boolean) {
        val colorRes = if (running) R.color.accent_active else R.color.accent_danger
        binding.statusDot.setBackgroundColor(ContextCompat.getColor(this, colorRes))
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, serviceBinder: IBinder?) {
            val service = (serviceBinder as CommandaSessionService.LocalBinder).getService()
            sessionService = service
            isBound = true
            service.onServiceTerminated = { runOnUiThread { finish() } }
            service.sessionController.uiCallbacks = sessionUiCallbacks
            setupController.bind(service.runtimeInstaller)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            sessionService = null
            isBound = false
        }
    }

    private val sessionUiCallbacks = object : SessionController.UiCallbacks {
        override fun onTextChanged(session: TerminalSession) {
            binding.terminalView.onScreenUpdated()
        }

        override fun onTitleChanged(session: TerminalSession) = Unit

        override fun onSessionFinished(session: TerminalSession) {
            updateStatusDot(false)
            binding.terminalView.onScreenUpdated()
        }

        override fun onSessionSwitched(session: TerminalSession, profile: SessionProfile) {
            binding.terminalView.attachSession(session)
            binding.tvActiveProfile.text = profile.id
            updateStatusDot(true)
        }
    }
}
