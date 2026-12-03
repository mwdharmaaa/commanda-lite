package com.commanda.lite.domain.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SessionEnvironmentBuilderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun buildIsolatesProfileDirectoriesAndPaths() {
        val filesDir = tempFolder.newFolder("files")
        val usrDir = File(filesDir, "usr")
        val tmpDir = File(filesDir, "tmp")
        val manager = ProfileManager(File(filesDir, "sessions"))
        val profile = manager.createProfile("work-alpha")

        val env = SessionEnvironmentBuilder(usrDir, tmpDir).build(profile).associate { entry ->
            val idx = entry.indexOf('=')
            entry.substring(0, idx) to entry.substring(idx + 1)
        }

        assertEquals(profile.homeDir.absolutePath, env["HOME"])
        assertEquals(profile.ghAuthDir.absolutePath, env["GH_CONFIG_DIR"])
        assertEquals(profile.antigravityDir.absolutePath, env["JETSKI_APP_DATA_DIR"])
        assertEquals(profile.antigravityDir.absolutePath, env["ANTIGRAVITY_APP_DATA_DIR"])
        assertEquals(File(profile.homeDir, ".gemini").absolutePath, env["ANTIGRAVITY_GEMINI_DIR"])
        assertEquals(profile.gitConfigFile.absolutePath, env["GIT_CONFIG_GLOBAL"])
        assertEquals("unix:path=/dev/null", env["DBUS_SESSION_BUS_ADDRESS"])
        assertEquals(usrDir.absolutePath, env["PREFIX"])
        assertEquals(File(usrDir, "lib").absolutePath, env["LD_LIBRARY_PATH"])
        assertTrue(env["PATH"]!!.startsWith("${File(usrDir, "bin").absolutePath}:"))
        assertEquals(File(usrDir, "etc/tls/cert.pem").absolutePath, env["SSL_CERT_FILE"])
        assertEquals("xterm-256color", env["TERM"])
    }
}
