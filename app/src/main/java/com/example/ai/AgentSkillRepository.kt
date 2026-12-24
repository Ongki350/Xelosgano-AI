package com.example.ai

import java.io.File

object AgentSkillRepository {
    const val SKILLS_DIR_PATH = "/sdcard/Xelosgano/skills"

    @JvmOverloads
    fun listSkills(allowShellFallback: Boolean = true): List<String> {
        val dir = File(SKILLS_DIR_PATH)
        if (dir.exists() && dir.isDirectory && dir.canRead()) {
            return try {
                dir.listFiles()
                    ?.filter { it.isFile && it.name.endsWith(".md", ignoreCase = true) }
                    ?.map { it.name.removeSuffix(".md").removeSuffix(".MD") }
                    ?.filter { it.isNotBlank() }
                    ?.sorted()
                    .orEmpty()
            } catch (_: Throwable) {
                emptyList()
            }
        }

        if (!allowShellFallback || !RootShellExecutor.isRootAvailable()) {
            return emptyList()
        }

        val shellOut = RootShellExecutor.execute("ls -1 \"$SKILLS_DIR_PATH\" 2>/dev/null", 5L)
        if (shellOut.startsWith("Error:", ignoreCase = true) ||
            shellOut.contains("No such file", ignoreCase = true) ||
            shellOut.contains("Perintah berhasil dieksekusi tanpa output", ignoreCase = true)
        ) {
            return emptyList()
        }

        return shellOut.lineSequence()
            .map { it.trim() }
            .filter { it.endsWith(".md", ignoreCase = true) }
            .map { it.substringBeforeLast(".") }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
            .toList()
    }

    fun loadSkill(name: String): String? {
        val cleanName = sanitizeSkillName(name)
        if (cleanName.isEmpty()) return null

        val fileName = if (cleanName.endsWith(".md", ignoreCase = true)) {
            cleanName
        } else {
            "$cleanName.md"
        }
        val targetFile = File(SKILLS_DIR_PATH, fileName)

        try {
            if (targetFile.exists() && targetFile.isFile && targetFile.canRead()) {
                return targetFile.readText(Charsets.UTF_8)
            }
        } catch (_: Throwable) {
        }

        if (!RootShellExecutor.isRootAvailable()) {
            return null
        }

        val shellOut = RootShellExecutor.readFile(targetFile.absolutePath)
        return if (
            shellOut.startsWith("Error:", ignoreCase = true) ||
            shellOut.contains("No such file", ignoreCase = true) ||
            shellOut.contains("can't open", ignoreCase = true)
        ) {
            null
        } else {
            shellOut
        }
    }

    fun saveSkill(name: String, content: String): String {
        val cleanName = sanitizeSkillName(name)
        if (cleanName.isEmpty()) return "Error: Nama skill tidak valid."
        val fileName = if (cleanName.endsWith(".md", ignoreCase = true)) cleanName else "$cleanName.md"
        val targetPath = "$SKILLS_DIR_PATH/$fileName"

        return try {
            val dir = File(SKILLS_DIR_PATH)
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, fileName)
            file.writeText(content, Charsets.UTF_8)
            "Skill '$cleanName' disimpan ke $targetPath."
        } catch (t: Throwable) {
            if (RootShellExecutor.isRootAvailable()) {
                RootShellExecutor.writeFile(targetPath, content)
            } else {
                "Error: Tidak dapat menyimpan skill ke $targetPath (${t.message ?: "izin penyimpanan ditolak"})."
            }
        }
    }

    @JvmOverloads
    fun formatSkillsSummary(allowShellFallback: Boolean = true): String {
        val skills = listSkills(allowShellFallback)
        return if (skills.isEmpty()) {
            "(belum ada skill .md di $SKILLS_DIR_PATH)"
        } else {
            skills.joinToString(", ")
        }
    }

    private fun sanitizeSkillName(raw: String): String {
        return raw.trim()
            .removeSurrounding("`")
            .removeSurrounding("\"")
            .replace("..", "")
            .substringAfterLast("/")
            .trim()
    }
}
