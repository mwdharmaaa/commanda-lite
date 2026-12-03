package com.commanda.lite.domain.runtime

import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

/**
 * Release metadata for the Antigravity CLI android_arm64 binary.
 */
data class AgyReleaseManifest(
    val version: String,
    val url: String,
    val sha512: String
)

/**
 * Parses official Antigravity and Termux release JSON payloads and verifies SHA512 checksums.
 */
object RuntimeManifestParser {

    const val AGY_MANIFEST_URL =
        "https://antigravity-cli-auto-updater-974169037036.us-central1.run.app/manifests/android_arm64.json"
    const val TERMUX_LATEST_RELEASE_API =
        "https://api.github.com/repos/termux/termux-packages/releases/latest"
    const val FALLBACK_BOOTSTRAP_URL =
        "https://github.com/termux/termux-packages/releases/download/bootstrap-2026.11.29-r1%2Bapt.android-7/bootstrap-aarch64.zip"

    fun parseAgyManifest(json: String): AgyReleaseManifest {
        val version = extractJsonString(json, "version")
            ?: throw IllegalArgumentException("Missing version in agy manifest")
        val url = extractJsonString(json, "url")
            ?: throw IllegalArgumentException("Missing url in agy manifest")
        val sha512 = extractJsonString(json, "sha512")?.lowercase()
            ?: throw IllegalArgumentException("Missing sha512 in agy manifest")
        require(sha512.length == 128) { "Invalid sha512 length in agy manifest" }
        return AgyReleaseManifest(version = version, url = url, sha512 = sha512)
    }

    fun parseTermuxAarch64Url(releaseJson: String): String {
        val regex = Regex(""""browser_download_url"\s*:\s*"([^"]*bootstrap-aarch64\.zip)"""")
        val match = regex.find(releaseJson)
            ?: throw IllegalArgumentException("Missing bootstrap-aarch64.zip URL in release JSON")
        return match.groupValues[1]
    }

    fun verifySha512(file: File, expectedHex: String): Boolean {
        val digest = MessageDigest.getInstance("SHA-512")
        val buffer = ByteArray(16384)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        return actual.equals(expectedHex.trim(), ignoreCase = true)
    }

    private fun extractJsonString(json: String, key: String): String? {
        val regex = Regex(""""${Regex.escape(key)}"\s*:\s*"([^"]+)"""")
        return regex.find(json)?.groupValues?.get(1)
    }
}
