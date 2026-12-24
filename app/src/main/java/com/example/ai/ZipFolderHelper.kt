package com.example.ai

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Pure Kotlin/Java utility for creating folders, creating/extracting/listing ZIP archives,
 * and deleting paths recursively. Requires no root access and no native .so libraries.
 */
object ZipFolderHelper {
    private const val BUFFER_SIZE = 8192

    /**
     * Create a folder and all missing parent directories.
     */
    fun createFolder(path: String): Boolean {
        val clean = path.trim()
        if (clean.isEmpty()) return false
        return try {
            val dir = File(clean)
            if (dir.exists()) {
                dir.isDirectory
            } else {
                dir.mkdirs()
            }
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    /**
     * Compress a file or directory (recursively) into a ZIP archive at [zipPath].
     */
    fun createZip(sourcePath: String, zipPath: String): Boolean {
        val cleanSource = sourcePath.trim()
        val cleanZip = zipPath.trim()
        if (cleanSource.isEmpty() || cleanZip.isEmpty()) return false

        return try {
            val sourceFile = File(cleanSource)
            if (!sourceFile.exists()) return false

            val outZipFile = File(cleanZip)
            outZipFile.parentFile?.let { parent ->
                if (!parent.exists() && !parent.mkdirs()) {
                    return false
                }
            }

            val canonicalZipPath = outZipFile.canonicalPath
            val baseDir = if (sourceFile.isDirectory) sourceFile else sourceFile.parentFile

            ZipOutputStream(BufferedOutputStream(FileOutputStream(outZipFile))).use { zos ->
                if (sourceFile.isFile) {
                    addFileToZip(zos, sourceFile, sourceFile.name, canonicalZipPath)
                } else {
                    addDirectoryToZip(zos, sourceFile, baseDir ?: sourceFile, canonicalZipPath)
                }
                zos.finish()
            }
            outZipFile.exists() && outZipFile.isFile
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private fun addDirectoryToZip(
        zos: ZipOutputStream,
        dir: File,
        baseDir: File,
        canonicalZipPath: String
    ) {
        val children = dir.listFiles() ?: return
        if (children.isEmpty()) {
            val relPath = dir.toRelativeString(baseDir).replace(File.separatorChar, '/')
            if (relPath.isNotEmpty() && relPath != ".") {
                val entryName = if (relPath.endsWith("/")) relPath else "$relPath/"
                zos.putNextEntry(ZipEntry(entryName))
                zos.closeEntry()
            }
            return
        }

        for (child in children) {
            if (child.canonicalPath == canonicalZipPath) {
                // Skip self-inclusion if output ZIP is located inside sourcePath
                continue
            }
            if (child.isDirectory) {
                addDirectoryToZip(zos, child, baseDir, canonicalZipPath)
            } else if (child.isFile) {
                val relPath = child.toRelativeString(baseDir).replace(File.separatorChar, '/')
                addFileToZip(zos, child, relPath, canonicalZipPath)
            }
        }
    }

    private fun addFileToZip(
        zos: ZipOutputStream,
        file: File,
        entryName: String,
        canonicalZipPath: String
    ) {
        if (file.canonicalPath == canonicalZipPath) return
        val buffer = ByteArray(BUFFER_SIZE)
        BufferedInputStream(FileInputStream(file), BUFFER_SIZE).use { bis ->
            val entry = ZipEntry(entryName)
            entry.time = file.lastModified()
            zos.putNextEntry(entry)
            while (true) {
                val read = bis.read(buffer)
                if (read <= 0) break
                zos.write(buffer, 0, read)
            }
            zos.closeEntry()
        }
    }

    /**
     * Extract all entries from [zipPath] into [destFolder], guarding against zip-slip path traversal.
     */
    fun extractZip(zipPath: String, destFolder: String): Boolean {
        val cleanZip = zipPath.trim()
        val cleanDest = destFolder.trim()
        if (cleanZip.isEmpty() || cleanDest.isEmpty()) return false

        return try {
            val zipFile = File(cleanZip)
            if (!zipFile.exists() || !zipFile.isFile) return false

            val destDir = File(cleanDest)
            if (!destDir.exists() && !destDir.mkdirs()) return false
            val canonicalDestPrefix = destDir.canonicalPath + File.separator
            val buffer = ByteArray(BUFFER_SIZE)

            ZipInputStream(BufferedInputStream(FileInputStream(zipFile), BUFFER_SIZE)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val targetFile = File(destDir, entry.name)
                    val canonicalTarget = targetFile.canonicalPath
                    if (!canonicalTarget.startsWith(canonicalDestPrefix) &&
                        canonicalTarget != destDir.canonicalPath
                    ) {
                        throw IOException("Blocked unsafe ZIP entry path: ${entry.name}")
                    }

                    if (entry.isDirectory) {
                        if (!targetFile.exists() && !targetFile.mkdirs()) {
                            throw IOException("Failed to create directory: ${targetFile.absolutePath}")
                        }
                    } else {
                        targetFile.parentFile?.let { parent ->
                            if (!parent.exists() && !parent.mkdirs()) {
                                throw IOException("Failed to create parent directory: ${parent.absolutePath}")
                            }
                        }
                        BufferedOutputStream(FileOutputStream(targetFile), BUFFER_SIZE).use { bos ->
                            while (true) {
                                val read = zis.read(buffer)
                                if (read <= 0) break
                                bos.write(buffer, 0, read)
                            }
                            bos.flush()
                        }
                    }
                    zis.closeEntry()
                }
            }
            true
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    /**
     * List all entries in a ZIP archive with human-readable file sizes.
     */
    fun listZipContents(zipPath: String): List<String> {
        val cleanZip = zipPath.trim()
        if (cleanZip.isEmpty()) return emptyList()

        return try {
            val file = File(cleanZip)
            if (!file.exists() || !file.isFile) return emptyList()

            ZipFile(file).use { zf ->
                val result = mutableListOf<String>()
                val entries = zf.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val label = if (entry.isDirectory) {
                        "[FOLDER] ${entry.name}"
                    } else {
                        "${entry.name} (${formatSize(entry.size)})"
                    }
                    result.add(label)
                }
                result
            }
        } catch (_: IOException) {
            emptyList()
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    /**
     * Delete a file or directory recursively.
     */
    fun deletePath(path: String): Boolean {
        val clean = path.trim()
        if (clean.isEmpty()) return false

        return try {
            val target = File(clean)
            if (!target.exists()) return false
            if (target.isDirectory) {
                target.deleteRecursively()
            } else {
                target.delete()
            }
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 0L) return "ukuran tidak diketahui"
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }
}
