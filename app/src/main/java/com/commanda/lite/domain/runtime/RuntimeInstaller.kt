package com.commanda.lite.domain.runtime

import android.system.Os
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Installs and verifies the native Android ARM64 bootstrap and Antigravity CLI (agy) binary.
 */
class RuntimeInstaller(private val filesDir: File) {

    val usrDir: File get() = File(filesDir, "usr")
    val tmpDir: File get() = File(filesDir, "tmp")
    val bashBinary: File get() = File(usrDir, "bin/bash")
    val agyBinary: File get() = File(usrDir, "bin/agy")

    fun isBootstrapReady(): Boolean = bashBinary.isFile && bashBinary.canExecute()

    fun isAgyReady(): Boolean = agyBinary.isFile && agyBinary.canExecute()

    fun isRuntimeReady(): Boolean = isBootstrapReady() && isAgyReady()

    fun installAllOnline(onProgress: (String) -> Unit) {
        tmpDir.mkdirs()
        if (!isBootstrapReady()) {
            onProgress("Resolving Termux aarch64 bootstrap URL...")
            val bootstrapUrl = runCatching {
                RuntimeManifestParser.parseTermuxAarch64Url(
                    httpGetText(RuntimeManifestParser.TERMUX_LATEST_RELEASE_API)
                )
            }.getOrDefault(RuntimeManifestParser.FALLBACK_BOOTSTRAP_URL)

            val zipTemp = File(tmpDir, "bootstrap-aarch64.zip")
            onProgress("Downloading Termux ARM64 bootstrap...")
            downloadToFile(bootstrapUrl, zipTemp)
            try {
                FileInputStream(zipTemp).use { installBootstrapFromStream(it, onProgress) }
            } finally {
                zipTemp.delete()
            }
        }

        if (!isAgyReady()) {
            onProgress("Fetching Antigravity CLI (android_arm64) manifest...")
            val manifest = RuntimeManifestParser.parseAgyManifest(
                httpGetText(RuntimeManifestParser.AGY_MANIFEST_URL)
            )
            val tarTemp = File(tmpDir, "cli_android_arm64.tar.gz")
            onProgress("Downloading agy v${manifest.version} (android_arm64)...")
            downloadToFile(manifest.url, tarTemp)
            try {
                onProgress("Verifying SHA512 checksum...")
                if (!RuntimeManifestParser.verifySha512(tarTemp, manifest.sha512)) {
                    throw SecurityException("SHA512 verification failed for agy tarball")
                }
                FileInputStream(tarTemp).use { installAgyFromStream(it, onProgress) }
            } finally {
                tarTemp.delete()
            }
        }
        onProgress("Runtime ready")
    }

    fun installBootstrapFromStream(zipInput: InputStream, onProgress: (String) -> Unit) {
        tmpDir.mkdirs()
        val staging = File(filesDir, "usr-staging")
        if (staging.exists()) staging.deleteRecursively()
        staging.mkdirs()

        onProgress("Extracting ARM64 bootstrap...")
        ArchiveExtractor.extractBootstrapZip(
            zipInput = zipInput,
            stagingDir = staging,
            setExecutable = { file -> Os.chmod(file.absolutePath, 493) },
            createSymlink = { target, link -> Os.symlink(target, link.absolutePath) }
        )

        if (usrDir.exists()) usrDir.deleteRecursively()
        if (!staging.renameTo(usrDir)) {
            throw IllegalStateException("Failed to activate staged usr directory")
        }
    }

    fun installAgyFromStream(tarGzInput: InputStream, onProgress: (String) -> Unit) {
        tmpDir.mkdirs()
        if (!usrDir.isDirectory) {
            File(usrDir, "bin").mkdirs()
        }
        onProgress("Extracting agy binary...")
        val stagingBinary = File(tmpDir, "agy.staging")
        ArchiveExtractor.extractBinaryFromTarGz(
            tarGzInput = tarGzInput,
            targetBinaryName = "antigravity",
            destFile = stagingBinary
        )
        Os.chmod(stagingBinary.absolutePath, 493)
        if (agyBinary.exists()) agyBinary.delete()
        if (!stagingBinary.renameTo(agyBinary)) {
            throw IllegalStateException("Failed to move agy binary into usr/bin")
        }
    }

    private fun httpGetText(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 30000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "CommandaLite/0.1.0")
        }
        return conn.inputStream.bufferedReader().use { it.readText() }
    }

    private fun downloadToFile(urlString: String, dest: File) {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 120000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "CommandaLite/0.1.0")
        }
        val buffer = ByteArray(16384)
        conn.inputStream.use { input ->
            FileOutputStream(dest).use { out ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                }
            }
        }
    }
}
