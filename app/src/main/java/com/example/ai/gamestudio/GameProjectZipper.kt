package com.example.ai.gamestudio

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.ai.GameAgentHelper
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object GameProjectZipper {

    private const val BUFFER_SIZE = 8192

    fun zipProject(context: Context, projectName: String): File? {
        val gamesRoot = File(context.filesDir, "games")
        val sanitized = GameAgentHelper.sanitizeProjectFolder(projectName)
        val rawTrimmed = projectName.trim()

        val sourceDir = when {
            rawTrimmed.isNotEmpty() &&
                !rawTrimmed.contains("/") &&
                !rawTrimmed.contains("\\") &&
                rawTrimmed != "." &&
                rawTrimmed != ".." &&
                File(gamesRoot, rawTrimmed).let { it.exists() && it.isDirectory } ->
                File(gamesRoot, rawTrimmed)

            else -> File(gamesRoot, sanitized)
        }

        if (!sourceDir.exists() || !sourceDir.isDirectory) {
            return null
        }

        val outputDir = context.getExternalFilesDir(null) ?: context.filesDir
        if (!outputDir.exists()) {
            outputDir.mkdirs()
        }

        val zipFileName = "${sanitized}_export.zip"
        val outputZipFile = File(outputDir, zipFileName)
        return zipDirectory(sourceDir, outputZipFile)
    }

    fun zipDirectory(sourceDir: File, outputZipFile: File): File? {
        if (!sourceDir.exists() || !sourceDir.isDirectory) {
            return null
        }

        val allFiles = collectFilesRecursively(sourceDir)
        if (allFiles.isEmpty()) {
            return null
        }

        outputZipFile.parentFile?.mkdirs()
        if (outputZipFile.exists()) {
            outputZipFile.delete()
        }

        val rootPath = sourceDir.toPath().toAbsolutePath().normalize()

        return try {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(outputZipFile))).use { zos ->
                val buffer = ByteArray(BUFFER_SIZE)
                for (file in allFiles) {
                    val relativePath = rootPath
                        .relativize(file.toPath().toAbsolutePath().normalize())
                        .toString()
                        .replace("\\", "/")

                    if (relativePath.isBlank()) continue

                    val entry = ZipEntry(relativePath).apply {
                        time = file.lastModified()
                    }
                    zos.putNextEntry(entry)
                    BufferedInputStream(FileInputStream(file), BUFFER_SIZE).use { bis ->
                        var bytesRead: Int
                        while (bis.read(buffer).also { bytesRead = it } != -1) {
                            zos.write(buffer, 0, bytesRead)
                        }
                    }
                    zos.closeEntry()
                }
                zos.flush()
            }
            if (outputZipFile.exists() && outputZipFile.length() > 0L) outputZipFile else null
        } catch (_: Throwable) {
            outputZipFile.delete()
            null
        }
    }

    private fun collectFilesRecursively(dir: File): List<File> {
        val result = mutableListOf<File>()
        val children = dir.listFiles()?.sortedBy { it.name } ?: return result
        for (child in children) {
            if (child.isDirectory) {
                result.addAll(collectFilesRecursively(child))
            } else if (child.isFile) {
                result.add(child)
            }
        }
        return result
    }

    fun shareZipFile(context: Context, zipFile: File): Boolean {
        if (!zipFile.exists() || !zipFile.isFile) return false
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                zipFile
            )
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, zipFile.name)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, "Bagikan Proyek Game (.zip)").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
            true
        } catch (_: Throwable) {
            false
        }
    }
}
