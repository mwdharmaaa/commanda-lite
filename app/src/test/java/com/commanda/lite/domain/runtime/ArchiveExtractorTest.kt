package com.commanda.lite.domain.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ArchiveExtractorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun parseSymlinksAndExtractZipSafely() {
        val zipBytes = ByteArrayOutputStream().use { out ->
            ZipOutputStream(out).use { zos ->
                zos.putNextEntry(ZipEntry("bin/bash"))
                zos.write("#!/bin/sh\n".toByteArray())
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("SYMLINKS.txt"))
                zos.write("bash\u2190bin/sh\n".toByteArray())
                zos.closeEntry()
            }
            out.toByteArray()
        }

        val stagingDir = tempFolder.newFolder("usr-staging")
        val recordedSymlinks = mutableListOf<Pair<String, String>>()
        val recordedExecPaths = mutableListOf<String>()

        ArchiveExtractor.extractBootstrapZip(
            zipInput = ByteArrayInputStream(zipBytes),
            stagingDir = stagingDir,
            setExecutable = { file -> recordedExecPaths.add(file.relativeTo(stagingDir).path) },
            createSymlink = { target, link ->
                recordedSymlinks.add(target to link.relativeTo(stagingDir).path)
            }
        )

        assertTrue(File(stagingDir, "bin/bash").isFile)
        assertEquals(listOf("bin/bash"), recordedExecPaths)
        assertEquals(listOf("bash" to "bin/sh"), recordedSymlinks)
    }

    @Test(expected = SecurityException::class)
    fun rejectZipSlipTraversalEntry() {
        val maliciousZip = ByteArrayOutputStream().use { out ->
            ZipOutputStream(out).use { zos ->
                zos.putNextEntry(ZipEntry("../../evil.sh"))
                zos.write("bad".toByteArray())
                zos.closeEntry()
            }
            out.toByteArray()
        }

        ArchiveExtractor.extractBootstrapZip(
            zipInput = ByteArrayInputStream(maliciousZip),
            stagingDir = tempFolder.newFolder("staging"),
            setExecutable = {},
            createSymlink = { _, _ -> }
        )
    }

    @Test
    fun extractSingleBinaryFromTarGz() {
        val payload = "ELF_ARM64_MOCK_BINARY".toByteArray()
        val tarGzBytes = buildMinimalTarGz("antigravity", payload)
        val outFile = File(tempFolder.root, "agy")

        ArchiveExtractor.extractBinaryFromTarGz(
            tarGzInput = ByteArrayInputStream(tarGzBytes),
            targetBinaryName = "antigravity",
            destFile = outFile
        )

        assertTrue(outFile.isFile)
        assertEquals("ELF_ARM64_MOCK_BINARY", outFile.readText())
    }

    private fun buildMinimalTarGz(fileName: String, content: ByteArray): ByteArray {
        val header = ByteArray(512)
        val nameBytes = fileName.toByteArray()
        System.arraycopy(nameBytes, 0, header, 0, nameBytes.size)
        val modeBytes = "0000755\u0000".toByteArray()
        System.arraycopy(modeBytes, 0, header, 100, modeBytes.size)
        val sizeStr = "%011o\u0000".format(content.size)
        System.arraycopy(sizeStr.toByteArray(), 0, header, 124, 12)
        header[156] = '0'.code.toByte()
        System.arraycopy("ustar\u000000".toByteArray(), 0, header, 257, 8)

        // Compute unsigned checksum
        for (i in 148 until 156) header[i] = ' '.code.toByte()
        var sum = 0
        for (b in header) sum += (b.toInt() and 0xFF)
        val chk = "%06o\u0000 ".format(sum).toByteArray()
        System.arraycopy(chk, 0, header, 148, 8)

        val paddedSize = ((content.size + 511) / 512) * 512
        val dataBlock = ByteArray(paddedSize)
        System.arraycopy(content, 0, dataBlock, 0, content.size)

        return ByteArrayOutputStream().use { out ->
            GZIPOutputStream(out).use { gz ->
                gz.write(header)
                gz.write(dataBlock)
                gz.write(ByteArray(1024))
            }
            out.toByteArray()
        }
    }
}
