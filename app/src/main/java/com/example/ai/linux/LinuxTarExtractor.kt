package com.example.ai.linux

import android.system.Os
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream

/**
 * Extractor `.tar` dan `.tar.gz` murni Kotlin (POSIX/USTAR + GNU LongName + PAX path/linkpath)
 * untuk memasang rootfs Linux (Alpine, Debian, Ubuntu) di penyimpanan internal aplikasi
 * tanpa memerlukan dependensi tambahan maupun akses root.
 */
object LinuxTarExtractor {
    private const val BLOCK_SIZE = 512
    private const val TYPE_FILE_OLD = 0.toByte()
    private const val TYPE_FILE = '0'.code.toByte()
    private const val TYPE_HARDLINK = '1'.code.toByte()
    private const val TYPE_SYMLINK = '2'.code.toByte()
    private const val TYPE_DIR = '5'.code.toByte()
    private const val TYPE_GNU_LONGNAME = 'L'.code.toByte()
    private const val TYPE_GNU_LONGLINK = 'K'.code.toByte()
    private const val TYPE_PAX_EXT = 'x'.code.toByte()
    private const val TYPE_PAX_GLOBAL = 'g'.code.toByte()

    data class ExtractSummary(
        val filesExtracted: Int,
        val dirsCreated: Int,
        val linksCreated: Int,
        val skippedEntries: Int
    )

    fun extractArchive(
        rawStream: InputStream,
        destDir: File,
        forceGzip: Boolean? = null,
        onProgress: (count: Int, currentPath: String) -> Unit = { _, _ -> }
    ): ExtractSummary {
        destDir.mkdirs()
        val destCanonical = destDir.canonicalPath
        val buffered = BufferedInputStream(rawStream, 64 * 1024)
        val isGzip = forceGzip ?: detectGzip(buffered)
        val tarStream: InputStream = if (isGzip) {
            BufferedInputStream(GZIPInputStream(buffered, 64 * 1024), 64 * 1024)
        } else {
            buffered
        }

        val header = ByteArray(BLOCK_SIZE)
        val copyBuf = ByteArray(32 * 1024)
        var pendingLongName: String? = null
        var pendingLongLink: String? = null
        var paxPath: String? = null
        var paxLinkPath: String? = null

        var filesCount = 0
        var dirsCount = 0
        var linksCount = 0
        var skippedCount = 0
        var totalProcessed = 0

        try {
            while (readFullyOrEof(tarStream, header)) {
                if (isAllZero(header)) break

                val typeFlag = header[156]
                val size = parseOctal(header, 124, 12)
                val mode = parseOctal(header, 100, 8).toInt() and 0x0FFF

                when (typeFlag) {
                    TYPE_GNU_LONGNAME -> {
                        val bytes = readExactBytes(tarStream, size.toInt())
                        skipPadding(tarStream, size)
                        pendingLongName = bytes.decodeToString().trimEnd('\u0000', '\n')
                        continue
                    }
                    TYPE_GNU_LONGLINK -> {
                        val bytes = readExactBytes(tarStream, size.toInt())
                        skipPadding(tarStream, size)
                        pendingLongLink = bytes.decodeToString().trimEnd('\u0000', '\n')
                        continue
                    }
                    TYPE_PAX_EXT, TYPE_PAX_GLOBAL -> {
                        val bytes = readExactBytes(tarStream, size.toInt())
                        skipPadding(tarStream, size)
                        if (typeFlag == TYPE_PAX_EXT) {
                            val pax = parsePaxHeaders(bytes.decodeToString())
                            pax["path"]?.let { paxPath = it }
                            pax["linkpath"]?.let { paxLinkPath = it }
                        }
                        continue
                    }
                }

                val baseName = parseNullTerminated(header, 0, 100)
                val prefix = parseNullTerminated(header, 345, 155)
                val rawEntryName = paxPath
                    ?: pendingLongName
                    ?: if (prefix.isNotEmpty()) "$prefix/$baseName" else baseName
                val rawLinkTarget = paxLinkPath
                    ?: pendingLongLink
                    ?: parseNullTerminated(header, 157, 100)

                pendingLongName = null
                pendingLongLink = null
                paxPath = null
                paxLinkPath = null

                val cleanName = sanitizeRelativePath(rawEntryName)
                if (cleanName.isEmpty()) {
                    skipBytesExact(tarStream, size)
                    skipPadding(tarStream, size)
                    skippedCount++
                    continue
                }

                val outFile = File(destDir, cleanName)
                if (!isInsideDest(destCanonical, outFile)) {
                    skipBytesExact(tarStream, size)
                    skipPadding(tarStream, size)
                    skippedCount++
                    continue
                }

                when (typeFlag) {
                    TYPE_DIR -> {
                        outFile.mkdirs()
                        if (mode != 0) {
                            runCatching { Os.chmod(outFile.absolutePath, mode or 0x1C0) }
                        }
                        skipBytesExact(tarStream, size)
                        skipPadding(tarStream, size)
                        dirsCount++
                    }
                    TYPE_FILE, TYPE_FILE_OLD -> {
                        outFile.parentFile?.mkdirs()
                        if (outFile.exists() || isSymlink(outFile)) {
                            runCatching { outFile.delete() }
                        }
                        FileOutputStream(outFile).use { fos ->
                            var remaining = size
                            while (remaining > 0L) {
                                val toRead = minOf(remaining, copyBuf.size.toLong()).toInt()
                                val n = tarStream.read(copyBuf, 0, toRead)
                                if (n <= 0) break
                                fos.write(copyBuf, 0, n)
                                remaining -= n
                            }
                        }
                        skipPadding(tarStream, size)
                        if (mode != 0) {
                            runCatching { Os.chmod(outFile.absolutePath, mode) }
                        }
                        filesCount++
                    }
                    TYPE_SYMLINK -> {
                        outFile.parentFile?.mkdirs()
                        if (outFile.exists() || isSymlink(outFile)) {
                            runCatching { outFile.delete() }
                        }
                        val created = runCatching {
                            Os.symlink(rawLinkTarget, outFile.absolutePath)
                            true
                        }.getOrDefault(false)
                        skipBytesExact(tarStream, size)
                        skipPadding(tarStream, size)
                        if (created) linksCount++ else skippedCount++
                    }
                    TYPE_HARDLINK -> {
                        outFile.parentFile?.mkdirs()
                        val cleanTarget = sanitizeRelativePath(rawLinkTarget)
                        val targetFile = File(destDir, cleanTarget)
                        if (outFile.exists() || isSymlink(outFile)) {
                            runCatching { outFile.delete() }
                        }
                        val linked = if (cleanTarget.isNotEmpty() && isInsideDest(destCanonical, targetFile) && targetFile.exists()) {
                            runCatching {
                                Os.link(targetFile.absolutePath, outFile.absolutePath)
                                true
                            }.getOrElse {
                                // Fallback copy bila filesystem Android menolak hardlink
                                runCatching {
                                    FileInputStream(targetFile).use { input ->
                                        FileOutputStream(outFile).use { output -> input.copyTo(output) }
                                    }
                                    true
                                }.getOrDefault(false)
                            }
                        } else {
                            false
                        }
                        skipBytesExact(tarStream, size)
                        skipPadding(tarStream, size)
                        if (linked) linksCount++ else skippedCount++
                    }
                    else -> {
                        // FIFO, device nodes, dsb. dilewati pada ekstraksi non-root
                        skipBytesExact(tarStream, size)
                        skipPadding(tarStream, size)
                        skippedCount++
                    }
                }

                totalProcessed++
                if (totalProcessed == 1 || totalProcessed % 100 == 0) {
                    onProgress(totalProcessed, cleanName)
                }
            }
            onProgress(totalProcessed, "Selesai")
        } finally {
            runCatching { tarStream.close() }
        }

        return ExtractSummary(
            filesExtracted = filesCount,
            dirsCreated = dirsCount,
            linksCreated = linksCount,
            skippedEntries = skippedCount
        )
    }

    private fun detectGzip(stream: BufferedInputStream): Boolean {
        stream.mark(4)
        val b0 = stream.read()
        val b1 = stream.read()
        stream.reset()
        return b0 == 0x1F && b1 == 0x8B
    }

    private fun readFullyOrEof(stream: InputStream, buf: ByteArray): Boolean {
        var offset = 0
        while (offset < buf.size) {
            val n = stream.read(buf, offset, buf.size - offset)
            if (n < 0) return false
            offset += n
        }
        return true
    }

    private fun readExactBytes(stream: InputStream, len: Int): ByteArray {
        val out = ByteArray(len.coerceAtLeast(0))
        var offset = 0
        while (offset < out.size) {
            val n = stream.read(out, offset, out.size - offset)
            if (n < 0) break
            offset += n
        }
        return out
    }

    private fun skipBytesExact(stream: InputStream, bytes: Long) {
        var remaining = bytes
        val sink = ByteArray(4096)
        while (remaining > 0L) {
            val skipped = stream.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val n = stream.read(sink, 0, minOf(remaining, sink.size.toLong()).toInt())
                if (n <= 0) break
                remaining -= n
            }
        }
    }

    private fun skipPadding(stream: InputStream, size: Long) {
        val rem = (size % BLOCK_SIZE).toInt()
        if (rem != 0) skipBytesExact(stream, (BLOCK_SIZE - rem).toLong())
    }

    private fun isAllZero(header: ByteArray): Boolean {
        for (b in header) if (b != 0.toByte()) return false
        return true
    }

    private fun parseNullTerminated(buf: ByteArray, offset: Int, length: Int): String {
        val end = (offset + length).coerceAtMost(buf.size)
        var i = offset
        while (i < end && buf[i] != 0.toByte()) i++
        return buf.copyOfRange(offset, i).decodeToString()
    }

    private fun parseOctal(buf: ByteArray, offset: Int, length: Int): Long {
        val end = (offset + length).coerceAtMost(buf.size)
        var result = 0L
        var started = false
        for (i in offset until end) {
            val b = buf[i].toInt() and 0xFF
            if (b == 0 || b == ' '.code) {
                if (started) break
                continue
            }
            if (b in '0'.code..'7'.code) {
                started = true
                result = (result shl 3) + (b - '0'.code)
            }
        }
        return result
    }

    private fun parsePaxHeaders(text: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        var idx = 0
        while (idx < text.length) {
            val spaceIdx = text.indexOf(' ', idx)
            if (spaceIdx <= idx) break
            val recLen = text.substring(idx, spaceIdx).toIntOrNull() ?: break
            val end = (idx + recLen).coerceAtMost(text.length)
            val entry = text.substring(spaceIdx + 1, end).trimEnd('\n')
            val eqIdx = entry.indexOf('=')
            if (eqIdx > 0) {
                result[entry.substring(0, eqIdx)] = entry.substring(eqIdx + 1)
            }
            idx = if (end > idx) end else break
        }
        return result
    }

    private fun sanitizeRelativePath(raw: String): String {
        var s = raw.replace('\\', '/').trim()
        while (s.startsWith("./")) s = s.removePrefix("./")
        s = s.trimStart('/')
        if (s.isEmpty() || s == ".") return ""
        val parts = s.split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.any { it == ".." }) return ""
        return parts.joinToString("/")
    }

    private fun isInsideDest(destCanonical: String, candidate: File): Boolean {
        val parentCanonical = candidate.parentFile?.canonicalPath ?: return false
        return parentCanonical == destCanonical || parentCanonical.startsWith("$destCanonical/")
    }

    private fun isSymlink(file: File): Boolean = runCatching {
        Os.lstat(file.absolutePath).st_mode and 0xF000 == 0xA000
    }.getOrDefault(false)
}
