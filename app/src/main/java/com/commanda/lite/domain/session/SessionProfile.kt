package com.commanda.lite.domain.session

import java.io.File

/**
 * Represents an isolated Commanda Lite user profile on disk.
 */
data class SessionProfile(
    val id: String,
    val rootDir: File,
    val homeDir: File,
    val ghAuthDir: File,
    val antigravityDir: File,
    val workspaceDir: File,
    val gitConfigFile: File
)
