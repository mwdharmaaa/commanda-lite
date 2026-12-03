package com.commanda.lite.domain.session

import java.io.File

/**
 * Manages isolated profile directories under files/sessions/<profile-id>.
 */
class ProfileManager(private val sessionsRoot: File) {

    fun ensureDefaultProfile(): SessionProfile {
        val existing = listProfiles()
        if (existing.isNotEmpty()) {
            return existing.first()
        }
        return createProfile(DEFAULT_PROFILE_ID)
    }

    fun listProfiles(): List<SessionProfile> {
        if (!sessionsRoot.isDirectory) return emptyList()
        return sessionsRoot.listFiles()
            .orEmpty()
            .filter { it.isDirectory && File(it, "home").isDirectory }
            .sortedBy { it.name }
            .map { buildDescriptor(it.name, it) }
    }

    fun getProfile(id: String): SessionProfile? {
        val sanitized = sanitizeId(id)
        val dir = File(sessionsRoot, sanitized)
        return if (dir.isDirectory) buildDescriptor(sanitized, dir) else null
    }

    fun createProfile(rawName: String): SessionProfile {
        val id = sanitizeId(rawName)
        require(id.isNotEmpty()) { "Profile name must contain letters or digits" }

        val rootDir = File(sessionsRoot, id)
        val descriptor = buildDescriptor(id, rootDir)

        descriptor.homeDir.mkdirs()
        descriptor.ghAuthDir.mkdirs()
        descriptor.antigravityDir.mkdirs()
        descriptor.workspaceDir.mkdirs()
        File(descriptor.homeDir, ".gemini").mkdirs()

        seedShellDefaults(descriptor)
        return descriptor
    }

    fun deleteProfile(id: String): Boolean {
        val profiles = listProfiles()
        if (profiles.size <= 1) return false

        val sanitized = sanitizeId(id)
        val target = File(sessionsRoot, sanitized)
        if (!target.isDirectory) return false
        return target.deleteRecursively()
    }

    private fun buildDescriptor(id: String, rootDir: File): SessionProfile {
        val homeDir = File(rootDir, "home")
        return SessionProfile(
            id = id,
            rootDir = rootDir,
            homeDir = homeDir,
            ghAuthDir = File(rootDir, "auth/gh"),
            antigravityDir = File(rootDir, "antigravity"),
            workspaceDir = File(rootDir, "workspace"),
            gitConfigFile = File(homeDir, ".gitconfig")
        )
    }

    private fun seedShellDefaults(profile: SessionProfile) {
        if (!profile.gitConfigFile.exists()) {
            val credentialsPath = File(profile.rootDir, "auth/git/credentials").absolutePath
            profile.gitConfigFile.writeText(
                "[credential]\n\thelper = store --file $credentialsPath\n"
            )
        }
        File(profile.rootDir, "auth/git").mkdirs()

        val bashrc = File(profile.homeDir, ".bashrc")
        if (!bashrc.exists()) {
            bashrc.writeText(
                """
                export PS1="[\u@commanda:${profile.id} \W]\$ "
                alias ll="ls -la"
                """.trimIndent() + "\n"
            )
        }
    }

    companion object {
        const val DEFAULT_PROFILE_ID = "session-1"

        fun sanitizeId(raw: String): String {
            return raw.trim()
                .lowercase()
                .replace(Regex("[^a-z0-9_-]+"), "-")
                .trim('-', '_')
                .take(32)
        }
    }
}
