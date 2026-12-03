package com.commanda.lite.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.commanda.lite.domain.session.ProfileManager
import com.commanda.lite.domain.session.SessionProfile

/**
 * Dialogs for profile switching, creation, deletion, and OEM battery exemptions.
 */
object ProfileDialogs {

    fun showProfileSwitcher(
        context: Context,
        profileManager: ProfileManager,
        activeProfileId: String?,
        onSelect: (SessionProfile) -> Unit,
        onCreateNew: () -> Unit
    ) {
        val profiles = profileManager.listProfiles()
        val labels = profiles.map { profile ->
            if (profile.id == activeProfileId) "${profile.id} (active)" else profile.id
        }.toTypedArray()

        AlertDialog.Builder(context)
            .setTitle("Isolated Profiles")
            .setItems(labels) { _, idx ->
                onSelect(profiles[idx])
            }
            .setPositiveButton("New Profile") { _, _ -> onCreateNew() }
            .setNeutralButton("Delete Profile") { _, _ ->
                showDeleteProfileDialog(context, profileManager, activeProfileId)
            }
            .setNegativeButton("Close", null)
            .show()
    }

    fun showCreateProfileDialog(
        context: Context,
        profileManager: ProfileManager,
        onCreated: (SessionProfile) -> Unit
    ) {
        val input = EditText(context).apply {
            hint = "e.g. session-2 or client-work"
            setSingleLine(true)
        }
        AlertDialog.Builder(context)
            .setTitle("Create Profile")
            .setView(input)
            .setPositiveButton("Create") { _, _ ->
                val raw = input.text?.toString().orEmpty()
                runCatching { profileManager.createProfile(raw) }
                    .onSuccess { profile -> onCreated(profile) }
                    .onFailure { err ->
                        Toast.makeText(context, err.message ?: "Invalid profile name", Toast.LENGTH_SHORT).show()
                    }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showDeleteProfileDialog(
        context: Context,
        profileManager: ProfileManager,
        activeProfileId: String?
    ) {
        val candidates = profileManager.listProfiles().filter { it.id != activeProfileId }
        if (candidates.isEmpty()) {
            Toast.makeText(context, "Switch away or create another profile first", Toast.LENGTH_SHORT).show()
            return
        }
        val names = candidates.map { it.id }.toTypedArray()
        AlertDialog.Builder(context)
            .setTitle("Delete Inactive Profile")
            .setItems(names) { _, idx ->
                val target = candidates[idx]
                profileManager.deleteProfile(target.id)
                Toast.makeText(context, "Deleted ${target.id}", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    @SuppressLint("BatteryLife")
    fun openBatteryOptimizationSettings(context: Context) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val intent = if (!pm.isIgnoringBatteryOptimizations(context.packageName)) {
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            Toast.makeText(context, "Open Settings > Battery > Unrestricted manually", Toast.LENGTH_LONG).show()
        }
    }
}
