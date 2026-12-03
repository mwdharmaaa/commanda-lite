package com.commanda.lite.ui

import android.content.Context
import android.net.Uri
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.commanda.lite.domain.runtime.RuntimeInstaller
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Coordinates online bootstrap/agy download and offline archive import on first launch.
 */
class SetupOverlayController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val overlay: LinearLayout,
    private val progressBar: ProgressBar,
    private val statusText: TextView,
    private val downloadButton: Button,
    private val importBootstrapButton: Button,
    private val importAgyButton: Button,
    private val onPickBootstrapZip: () -> Unit,
    private val onPickAgyTarGz: () -> Unit,
    private val onRuntimeReady: () -> Unit
) {

    fun bind(installer: RuntimeInstaller) {
        if (installer.isRuntimeReady()) {
            overlay.visibility = View.GONE
            onRuntimeReady()
            return
        }

        overlay.visibility = View.VISIBLE
        updateChecklistStatus(installer)

        downloadButton.setOnClickListener {
            runInstallTask(installer) {
                installer.installAllOnline { msg -> postStatus(msg) }
            }
        }
        importBootstrapButton.setOnClickListener { onPickBootstrapZip() }
        importAgyButton.setOnClickListener { onPickAgyTarGz() }
    }

    fun handleBootstrapZipSelected(installer: RuntimeInstaller, uri: Uri) {
        runInstallTask(installer) {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                installer.installBootstrapFromStream(stream) { msg -> postStatus(msg) }
            } ?: throw IllegalStateException("Cannot open selected bootstrap ZIP")
        }
    }

    fun handleAgyTarGzSelected(installer: RuntimeInstaller, uri: Uri) {
        runInstallTask(installer) {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                installer.installAgyFromStream(stream) { msg -> postStatus(msg) }
            } ?: throw IllegalStateException("Cannot open selected agy tarball")
        }
    }

    private fun runInstallTask(installer: RuntimeInstaller, block: () -> Unit) {
        setBusy(true)
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching(block) }
            setBusy(false)
            result.onSuccess {
                if (installer.isRuntimeReady()) {
                    overlay.visibility = View.GONE
                    onRuntimeReady()
                } else {
                    updateChecklistStatus(installer)
                }
            }.onFailure { err ->
                statusText.text = "Error: ${err.message ?: "Installation failed"}"
            }
        }
    }

    private fun updateChecklistStatus(installer: RuntimeInstaller) {
        val bootState = if (installer.isBootstrapReady()) "installed" else "missing"
        val agyState = if (installer.isAgyReady()) "installed" else "missing"
        statusText.text = "Bootstrap: $bootState | agy ARM64: $agyState"
    }

    private fun postStatus(message: String) {
        scope.launch(Dispatchers.Main) {
            statusText.text = message
        }
    }

    private fun setBusy(busy: Boolean) {
        progressBar.visibility = if (busy) View.VISIBLE else View.INVISIBLE
        downloadButton.isEnabled = !busy
        importBootstrapButton.isEnabled = !busy
        importAgyButton.isEnabled = !busy
    }
}
