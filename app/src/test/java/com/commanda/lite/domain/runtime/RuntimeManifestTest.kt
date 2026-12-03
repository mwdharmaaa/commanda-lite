package com.commanda.lite.domain.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

class RuntimeManifestTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun parseAndroidManifestJsonAndVerifySha512() {
        val json = """
            {
              "version": "1.5.23",
              "url": "https://storage.googleapis.com/antigravity-public/antigravity-cli/1.5.23-4790387785728000/android-arm/cli_android_arm64.tar.gz",
              "sha512": "3eb17c222090e3fbf32260b1a914c0ddf17c183879a3c044f8021b7a15de23034f5a080ef5ff0fb65c417e6543401b375118e2959edc233a9bcb1190f92fe282"
            }
        """.trimIndent()

        val manifest = RuntimeManifestParser.parseAgyManifest(json)
        assertEquals("1.5.23", manifest.version)
        assertTrue(manifest.url.endsWith("cli_android_arm64.tar.gz"))
        assertEquals(128, manifest.sha512.length)

        val payloadFile = File(tempFolder.root, "sample.bin")
        val content = "commanda-lite-payload".toByteArray()
        payloadFile.writeBytes(content)
        val expectedHash = MessageDigest.getInstance("SHA-512")
            .digest(content)
            .joinToString("") { "%02x".format(it) }

        assertTrue(RuntimeManifestParser.verifySha512(payloadFile, expectedHash))
        assertFalse(RuntimeManifestParser.verifySha512(payloadFile, "0".repeat(128)))
    }

    @Test
    fun extractBootstrapAssetUrlFromTermuxReleaseJson() {
        val releaseJson = """
            {
              "tag_name": "bootstrap-2026.11.29-r1+apt.android-7",
              "assets": [
                {
                  "name": "bootstrap-arm.zip",
                  "browser_download_url": "https://github.com/termux/termux-packages/releases/download/bootstrap-2026.11.29-r1%2Bapt.android-7/bootstrap-arm.zip"
                },
                {
                  "name": "bootstrap-aarch64.zip",
                  "browser_download_url": "https://github.com/termux/termux-packages/releases/download/bootstrap-2026.11.29-r1%2Bapt.android-7/bootstrap-aarch64.zip"
                }
              ]
            }
        """.trimIndent()

        val url = RuntimeManifestParser.parseTermuxAarch64Url(releaseJson)
        assertEquals(
            "https://github.com/termux/termux-packages/releases/download/bootstrap-2026.11.29-r1%2Bapt.android-7/bootstrap-aarch64.zip",
            url
        )
    }
}
