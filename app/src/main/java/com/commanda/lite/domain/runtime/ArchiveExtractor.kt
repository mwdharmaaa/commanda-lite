package com.commanda.lite.domain.runtime

import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

/**
 * Extracts Termux bootstrap ZIP archives and USTAR .tar.gz binary payloads safely.
 */
object ArchiveExtractor {

    private const val SYMLINK_DELIMITER = "\u2190"

    fun extractBootstrapZip(
        zipInput: InputStream,
        stagingDir: File,
        setExecutable: (File) -> Unit,
        createSymlink: (target: String, link: File) -> Unit
    ) {
        val canonicalRoot = stagingDir.canonicalFile
        val symlinks = mutableListOf<Pair<String, File>>()
        val buffer = ByteArray(16384)

        ZipInputStream(zipInput).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val name = entry.name
                if (name == "SYMLINKS.txt") {
                    val reader = BufferedReader(InputStreamReader(zis))
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val trimmed = line?.trim().orEmpty()
                        if (trimmed.isEmpty()) continue
                        val parts = trimmed.split(SYMLINK_DELIMITER)
                        require(parts.size == 2) { "Malformed SYMLINKS.txt line: $trimmed" }
                        val linkFile = resolveSafeChild(canonicalRoot, parts[1])
                        linkFile.parentFile?.mkdirs()
                        symlinks.add(parts[0] to linkFile)
                    }
                    continue
                }

                val targetFile = resolveSafeChild(canonicalRoot, name)
                if (entry.isDirectory) {
                    targetFile.mkdirs()
                } else {
                    targetFile.parentFile?.mkdirs()
                    FileOutputStream(targetFile).use { out ->
                        while (true) {
                            val read = zis.read(buffer)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                        }
                    }
                    if (shouldBeExecutable(name)) {
                        setExecutable(targetFile)
                    }
                }
            }
        }

        for ((target, link) in symlinks) {
            if (link.exists()) link.delete()
            createSymlink(target, link)
        }
    }

    fun extractBinaryFromTarGz(
        tarGzInput: InputStream,
        targetBinaryName: String,
        destFile: File
    ) {
        GZIPInputStream(tarGzInput).use { gz ->
            val header = ByteArray(512)
            while (readFully(gz, header)) {
                if (header.all { it == 0.toByte() }) break
                val rawName = parseTarName(header)
                val size = parseOctalSize(header, 124, 12)
                val typeFlag = header[156].toInt().toChar()

                val isRegularFile = typeFlag == '0' || typeFlag == '\u0000'
                val matchesTarget = rawName == targetBinaryName || rawName.endsWith("/$targetBinaryName")

                if (isRegularFile && matchesTarget) {
                    destFile.parentFile?.mkdirs()
                    copyExactBytes(gz, destFile, size)
                    return
                }
                skipExactBytes(gz, paddedBlockSize(size))
            }
        }
        throw IllegalStateException("Binary '$targetBinaryName' not found in archive")
    }

    private fun resolveSafeChild(canonicalRoot: File, relativePath: String): File {
        val candidate = File(canonicalRoot, relativePath).canonicalFile
        val rootPath = canonicalRoot.path
        if (candidate.path != rootPath && !candidate.path.startsWith("$rootPath${File.separator}")) {
            throw SecurityException("Blocked path traversal entry: $relativePath")
        }
        return candidate
    }

    private fun shouldBeExecutable(entryName: String): Boolean {
        return entryName.startsWith("bin/") ||
            entryName.startsWith("libexec/") ||
            entryName.startsWith("lib/apt/apt-helper") ||
            entryName.startsWith("lib/apt/methods") ||
            entryName == "etc/termux/bootstrap/termux-bootstrap-second-stage.sh"
    }

    private fun readFully(input: InputStream, buf: ByteArray): Boolean {
        var offset = 0
        while (offset < buf.size) {
            val read = input.read(buf, offset, buf.size - offset)
            if (read == -1) return offset > 0
            offset += read
        }
        return true
    }

    private fun parseTarName(header: ByteArray): String {
        val namePart = extractAscii(header, 0, 100)
        val prefixPart = extractAscii(header, 345, 155)
        return if (prefixPart.isNotEmpty()) "$prefixPart/$namePart" else namePart
    }

    private fun extractAscii(buf: ByteArray, offset: Int, maxLen: Int): String {
        var end = offset
        val limit = offset + maxLen
        while (end < limit && buf[end] != 0.toByte()) end++
        return String(buf, offset, end - offset, Charsets.UTF_8)
    }

    private fun parseOctalSize(buf: ByteArray, offset: Int, len: Int): Long {
        val raw = extractAscii(buf, offset, len).trim()
        return if (raw.isEmpty()) 0L else raw.toLong(8)
    }

    private fun paddedBlockSize(size: Long): Long {
        val rem = size % 512L
        return if (rem == 0L) size else size + (512L - rem)
    }

    private fun copyExactBytes(input: InputStream, destFile: File, size: Long) {
        val buffer = ByteArray(16384)
        var remaining = size
        FileOutputStream(destFile).use { out ->
            while (remaining > 0) {
                val toRead = minOf(remaining, buffer.size.toLong()).toInt()
                val read = input.read(buffer, 0, toRead)
                if (read <= 0) throw IllegalStateException("Unexpected EOF while extracting binary")
                out.write(buffer, 0, read)
                remaining -= read
            }
        }
    }

    private fun skipExactBytes(input: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val sink = ByteArray(8192)
        while (remaining > 0) {
            val toRead = minOf(remaining, sink.size.toLong()).toInt()
            val read = input.read(sink, 0, toRead)
            if (read <= 0) break
            remaining -= read
        }
    }
}
