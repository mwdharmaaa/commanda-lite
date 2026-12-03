package com.commanda.lite.domain.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProfileManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun ensureDefaultAndManageProfiles() {
        val sessionsRoot = tempFolder.newFolder("sessions")
        val manager = ProfileManager(sessionsRoot)

        val defaultProfile = manager.ensureDefaultProfile()
        assertEquals("session-1", defaultProfile.id)
        assertTrue(defaultProfile.homeDir.isDirectory)
        assertTrue(defaultProfile.ghAuthDir.isDirectory)
        assertTrue(defaultProfile.antigravityDir.isDirectory)
        assertTrue(defaultProfile.workspaceDir.isDirectory)
        assertTrue(defaultProfile.gitConfigFile.isFile)

        // Cannot delete the only profile
        assertFalse(manager.deleteProfile("session-1"))

        val second = manager.createProfile("Client / Work #2")
        assertEquals("client-work-2", second.id)
        assertEquals(listOf("client-work-2", "session-1"), manager.listProfiles().map { it.id })

        assertTrue(manager.deleteProfile("client-work-2"))
        assertEquals(listOf("session-1"), manager.listProfiles().map { it.id })
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectBlankSanitizedProfileName() {
        val manager = ProfileManager(tempFolder.newFolder("sessions"))
        manager.createProfile("///...")
    }
}
