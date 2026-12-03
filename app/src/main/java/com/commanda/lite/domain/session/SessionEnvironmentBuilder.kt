package com.commanda.lite.domain.session

import java.io.File

/**
 * Constructs isolated process environment variables for a single active TerminalSession.
 */
class SessionEnvironmentBuilder(
    private val usrDir: File,
    private val tmpDir: File
) {

    fun build(profile: SessionProfile): Array<String> {
        val binDir = File(usrDir, "bin").absolutePath
        val libDir = File(usrDir, "lib").absolutePath
        val tlsCert = File(usrDir, "etc/tls/cert.pem").absolutePath
        val gitExecPath = File(usrDir, "libexec/git-core").absolutePath
        val gitTemplateDir = File(usrDir, "share/git-core/templates").absolutePath
        val geminiDir = File(profile.homeDir, ".gemini").absolutePath

        val entries = linkedMapOf(
            "HOME" to profile.homeDir.absolutePath,
            "USER" to "commanda",
            "LOGNAME" to "commanda",
            "TERM" to "xterm-256color",
            "COLORTERM" to "truecolor",
            "LANG" to "en_US.UTF-8",
            "PREFIX" to usrDir.absolutePath,
            "TMPDIR" to tmpDir.absolutePath,
            "LD_LIBRARY_PATH" to libDir,
            "PATH" to "$binDir:/system/bin:/system/xbin",
            "SSL_CERT_FILE" to tlsCert,
            "CURL_CA_BUNDLE" to tlsCert,
            "GIT_SSL_CAINFO" to tlsCert,
            "GIT_EXEC_PATH" to gitExecPath,
            "GIT_TEMPLATE_DIR" to gitTemplateDir,
            "GIT_CONFIG_GLOBAL" to profile.gitConfigFile.absolutePath,
            "GH_CONFIG_DIR" to profile.ghAuthDir.absolutePath,
            "JETSKI_APP_DATA_DIR" to profile.antigravityDir.absolutePath,
            "ANTIGRAVITY_APP_DATA_DIR" to profile.antigravityDir.absolutePath,
            "ANTIGRAVITY_GEMINI_DIR" to geminiDir,
            "DBUS_SESSION_BUS_ADDRESS" to "unix:path=/dev/null",
            "COMMANDA_PROFILE" to profile.id
        )

        return entries.map { (k, v) -> "$k=$v" }.toTypedArray()
    }
}
