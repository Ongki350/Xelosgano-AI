package com.example.ai.games

import android.content.Context
import android.util.Log
import com.example.ai.BlockWorldRepository
import com.example.ai.ZipFolderHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SkillExecutionResult(
    val success: Boolean,
    val verified: Boolean,
    val message: String,
    val rawOutput: String
)

object BlockWorldSkillExecutor {
    private const val TAG = "BlockWorldSkillExec"
    private const val EXTERNAL_WORLD_DIR = "/sdcard/Xelosgano/block_world"
    private const val INTERNAL_WORLD_REL_DIR = "block_world"
    private const val BLUEPRINTS_DIR_NAME = "blueprints"
    private const val BACKUPS_DIR_NAME = "backups"

    @Volatile
    private var jsSkillRunner: (suspend (String) -> String)? = null

    fun registerJsRunner(runner: suspend (String) -> String) {
        jsSkillRunner = runner
    }

    fun unregisterJsRunner() {
        jsSkillRunner = null
    }

    suspend fun executeSkill(context: Context, skill: Skill, args: String = ""): String {
        val detailed = executeSkillDetailed(context, skill, args)
        return JSONObject().apply {
            put("success", detailed.success && detailed.verified)
            put("verified", detailed.verified)
            put("skill_id", skill.id)
            put("message", detailed.message)
        }.toString()
    }

    suspend fun executeSkillDetailed(
        context: Context,
        skill: Skill,
        args: String = ""
    ): SkillExecutionResult {
        if (BlockWorldSkillRepository.isZipSkill(skill.id)) {
            val (ok, message) = withContext(Dispatchers.IO) {
                executeZipSkillInternal(context, skill.id, args)
            }
            if (ok) {
                BlockWorldSkillRepository.incrementSuccess(context, skill.id)
            } else {
                BlockWorldSkillRepository.incrementFailure(context, skill.id)
            }
            val rawJson = JSONObject().apply {
                put("success", ok)
                put("skill_id", skill.id)
                put("message", message)
            }.toString()
            return SkillExecutionResult(
                success = ok,
                verified = ok,
                message = message,
                rawOutput = rawJson
            )
        }

        val runner = jsSkillRunner
        if (runner == null) {
            BlockWorldSkillRepository.incrementFailure(context, skill.id)
            return SkillExecutionResult(
                success = false,
                verified = false,
                message = "WebView Block World belum siap menjalankan skill.",
                rawOutput = ""
            )
        }

        val stateBefore = BlockWorldRepository.currentState.value
        val rawResult = try {
            withTimeoutOrNull(6000L) {
                runner(skill.code)
            } ?: "{\"success\":false,\"error\":\"Timeout menjalankan skill\"}"
        } catch (t: Throwable) {
            Log.w(TAG, "Skill '${skill.id}' error: ${t.message}", t)
            "{\"success\":false,\"error\":${JSONObject.quote(t.message ?: "JS execution error")}}"
        }

        // Allow bridge to deliver updated state JSON after skill runs
        delay(160L)
        val stateAfter = BlockWorldRepository.currentState.value

        val parsedJson = try {
            JSONObject(rawResult)
        } catch (_: Throwable) {
            null
        }

        val jsSuccess = parsedJson?.optBoolean("success", false) ?: false
        val jsMessage = when {
            parsedJson == null -> rawResult.take(120)
            !jsSuccess -> parsedJson.optString("error", parsedJson.optString("message", "Skill gagal"))
            else -> parsedJson.optString("message", "Skill '${skill.name}' berhasil dijalankan")
        }

        val verified = if (jsSuccess) {
            verifySkillResult(context, skill, stateBefore, stateAfter)
        } else {
            false
        }

        return if (jsSuccess && verified) {
            BlockWorldSkillRepository.incrementSuccess(context, skill.id)
            SkillExecutionResult(
                success = true,
                verified = true,
                message = jsMessage,
                rawOutput = rawResult
            )
        } else {
            BlockWorldSkillRepository.incrementFailure(context, skill.id)
            val failReason = if (!jsSuccess) {
                jsMessage
            } else {
                "Skill selesai tapi state dunia tidak berubah sesuai harapan — perlu replan."
            }
            SkillExecutionResult(
                success = false,
                verified = false,
                message = failReason,
                rawOutput = rawResult
            )
        }
    }

    /**
     * Pure Kotlin/Java executor for Block World ZIP & Folder skills (no root, no WebView JS).
     */
    suspend fun executeZipSkill(
        context: Context,
        skillName: String,
        args: String = ""
    ): String = withContext(Dispatchers.IO) {
        val (_, message) = executeZipSkillInternal(context, skillName, args)
        message
    }

    private fun executeZipSkillInternal(
        context: Context,
        skillName: String,
        rawArgs: String
    ): Pair<Boolean, String> {
        val key = skillName.trim().lowercase(Locale.ROOT)
        val args = rawArgs.trim()
        return try {
            when (key) {
                "saveworldtozip" -> handleSaveWorldToZip(context, args)
                "extractblueprintzip" -> handleExtractBlueprintZip(context, args)
                "listblueprintzips" -> handleListBlueprintZips(context)
                "makeworldfolder" -> handleMakeWorldFolder(context, args)
                "deleteworldfile" -> handleDeleteWorldFile(context, args)
                else -> false to "Skill ZIP & Folder '$skillName' tidak dikenal."
            }
        } catch (t: Throwable) {
            Log.w(TAG, "executeZipSkill '$skillName' error: ${t.message}", t)
            false to "Gagal menjalankan skill '$skillName': ${t.message ?: "Kesalahan tidak diketahui"}"
        }
    }

    private fun resolveWritableWorldDir(context: Context): File {
        return try {
            val external = File(EXTERNAL_WORLD_DIR)
            if ((external.exists() || external.mkdirs()) && external.isDirectory && external.canWrite()) {
                external
            } else {
                File(context.filesDir, INTERNAL_WORLD_REL_DIR).also { it.mkdirs() }
            }
        } catch (_: Throwable) {
            File(context.filesDir, INTERNAL_WORLD_REL_DIR).also { it.mkdirs() }
        }
    }

    private fun getKnownWorldDirs(context: Context): List<File> {
        val list = mutableListOf<File>()
        try {
            val ext = File(EXTERNAL_WORLD_DIR)
            if (ext.exists() && ext.isDirectory) list.add(ext)
        } catch (_: Throwable) {
            // Ignore inaccessible external storage
        }
        val internal = File(context.filesDir, INTERNAL_WORLD_REL_DIR)
        if (internal.exists() && internal.isDirectory && list.none { it.canonicalPath == internal.canonicalPath }) {
            list.add(internal)
        }
        return list
    }

    private fun isWithinDir(target: File, root: File): Boolean {
        return try {
            val rootPath = root.canonicalPath
            val targetPath = target.canonicalPath
            targetPath == rootPath || targetPath.startsWith(rootPath + File.separator)
        } catch (_: Throwable) {
            false
        }
    }

    private fun sanitizeName(raw: String, fallback: String): String {
        val cleaned = raw
            .trim()
            .removeSuffix(".zip")
            .replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
            .trim('_', '.', '-')
        return cleaned.ifBlank { fallback }.take(48)
    }

    private fun parseJsonOrNull(text: String): JSONObject? {
        if (!text.startsWith("{")) return null
        return try {
            JSONObject(text)
        } catch (_: Throwable) {
            null
        }
    }

    private fun handleSaveWorldToZip(context: Context, args: String): Pair<Boolean, String> {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val json = parseJsonOrNull(args)
        val rawName: String
        val rawDest: String

        when {
            json != null -> {
                rawName = json.optString("name", json.optString("folder", "")).trim()
                rawDest = json.optString("dest", json.optString("zipPath", "")).trim()
            }
            args.contains("\n---\n") -> {
                val parts = args.split("\n---\n", limit = 2)
                rawName = parts[0].trim()
                rawDest = parts.getOrNull(1)?.trim().orEmpty()
            }
            args.contains("---") -> {
                val parts = args.split("---", limit = 2)
                rawName = parts[0].trim()
                rawDest = parts.getOrNull(1)?.trim().orEmpty()
            }
            args.contains("\n") -> {
                val parts = args.lines().map { it.trim() }.filter { it.isNotEmpty() }
                rawName = parts.getOrNull(0).orEmpty()
                rawDest = parts.getOrNull(1).orEmpty()
            }
            else -> {
                rawName = args
                rawDest = ""
            }
        }

        val worldDir = resolveWritableWorldDir(context)
        val safeName = sanitizeName(rawName, "world_backup_$stamp")
        val sourceFolder = File(worldDir, safeName)
        if (!isWithinDir(sourceFolder, worldDir)) {
            return false to "Gagal: Nama folder backup tidak valid ('$rawName')."
        }
        if (!ZipFolderHelper.createFolder(sourceFolder.absolutePath)) {
            return false to "Gagal membuat folder backup: ${sourceFolder.absolutePath}"
        }

        // Write current world state JSON if available
        val stateJson = BlockWorldRepository.currentState.value
        val copiedNotes = mutableListOf<String>()
        if (stateJson.isNotBlank()) {
            File(sourceFolder, "world_state.json").writeText(stateJson, Charsets.UTF_8)
            copiedNotes.add("world_state.json")
        }

        // Copy existing blueprints if any
        val blueprintDir = File(worldDir, BLUEPRINTS_DIR_NAME)
        if (blueprintDir.exists() && blueprintDir.isDirectory) {
            val bpFiles = blueprintDir.listFiles()?.filter { it.exists() }.orEmpty()
            if (bpFiles.isNotEmpty()) {
                val bpDest = File(sourceFolder, BLUEPRINTS_DIR_NAME)
                ZipFolderHelper.createFolder(bpDest.absolutePath)
                bpFiles.forEach { file ->
                    runCatching {
                        file.copyRecursively(File(bpDest, file.name), overwrite = true)
                    }
                }
                copiedNotes.add("${bpFiles.size} blueprint")
            }
        }

        // Write backup metadata so the ZIP always has descriptive content
        val metaText = buildString {
            appendLine("Xelosgano Block World Backup")
            appendLine("Name: $safeName")
            appendLine("Timestamp: $stamp")
            val task = BlockWorldRepository.currentTask.value
            if (task.isNotBlank()) appendLine("Task: $task")
            appendLine("Contents: ${copiedNotes.ifEmpty { listOf("backup_info.txt") }.joinToString(", ")}")
        }
        File(sourceFolder, "backup_info.txt").writeText(metaText, Charsets.UTF_8)

        // Resolve destination ZIP file (fall back to internal backups dir if requested external path isn't writable)
        val requestedDest = if (rawDest.isBlank()) {
            File(File(worldDir, BACKUPS_DIR_NAME), "$safeName.zip")
        } else {
            val normalized = if (rawDest.endsWith(".zip", ignoreCase = true)) rawDest else "$rawDest.zip"
            val f = File(normalized)
            if (f.isAbsolute) f else File(worldDir, normalized)
        }

        val finalZipFile = if (requestedDest.parentFile?.let { it.exists() || it.mkdirs() } == true &&
            requestedDest.parentFile?.canWrite() == true
        ) {
            requestedDest
        } else {
            val fallbackDir = File(File(context.filesDir, INTERNAL_WORLD_REL_DIR), BACKUPS_DIR_NAME)
            fallbackDir.mkdirs()
            File(fallbackDir, requestedDest.name.ifBlank { "$safeName.zip" })
        }

        val zipped = ZipFolderHelper.createZip(sourceFolder.absolutePath, finalZipFile.absolutePath)
        return if (zipped) {
            val sizeText = ZipFolderHelper.formatSize(finalZipFile.length())
            val detail = if (copiedNotes.isNotEmpty()) " (${copiedNotes.joinToString(", ")})" else ""
            true to "World saved to ZIP: ${finalZipFile.name} [$sizeText]$detail\nLokasi: ${finalZipFile.absolutePath}"
        } else {
            false to "Gagal membuat file ZIP di ${finalZipFile.absolutePath}"
        }
    }

    private fun handleExtractBlueprintZip(context: Context, args: String): Pair<Boolean, String> {
        val json = parseJsonOrNull(args)
        val rawZipPath = (json?.let { it.optString("zipPath", it.optString("path", "")) } ?: args).trim()
        if (rawZipPath.isBlank()) {
            val zips = findAvailableZips(context)
            val hint = if (zips.isNotEmpty()) {
                " Contoh file tersedia: ${zips.first().absolutePath}"
            } else {
                ""
            }
            return false to "Argumen zipPath kosong. Kirim path file .zip blueprint yang ingin diekstrak.$hint"
        }

        val worldDir = resolveWritableWorldDir(context)
        val candidate = File(rawZipPath).let { f ->
            when {
                f.isAbsolute -> f
                File(worldDir, rawZipPath).exists() -> File(worldDir, rawZipPath)
                File(File(worldDir, BLUEPRINTS_DIR_NAME), rawZipPath).exists() ->
                    File(File(worldDir, BLUEPRINTS_DIR_NAME), rawZipPath)
                File(File(worldDir, BACKUPS_DIR_NAME), rawZipPath).exists() ->
                    File(File(worldDir, BACKUPS_DIR_NAME), rawZipPath)
                else -> File(worldDir, rawZipPath)
            }
        }

        if (!candidate.exists() || !candidate.isFile) {
            return false to "File ZIP tidak ditemukan: ${candidate.absolutePath}"
        }

        val blueprintDir = File(worldDir, BLUEPRINTS_DIR_NAME)
        if (!ZipFolderHelper.createFolder(blueprintDir.absolutePath)) {
            return false to "Gagal menyiapkan folder blueprint: ${blueprintDir.absolutePath}"
        }

        val entries = ZipFolderHelper.listZipContents(candidate.absolutePath)
        val ok = ZipFolderHelper.extractZip(candidate.absolutePath, blueprintDir.absolutePath)
        return if (ok) {
            true to "Blueprint ZIP '${candidate.name}' berhasil diekstrak ke ${blueprintDir.absolutePath} (${entries.size} item)."
        } else {
            false to "Gagal mengekstrak ZIP '${candidate.name}'. Pastikan file valid dan tidak rusak."
        }
    }

    private fun findAvailableZips(context: Context): List<File> {
        val seen = mutableSetOf<String>()
        val found = mutableListOf<File>()
        val dirsToScan = mutableListOf<File>()

        getKnownWorldDirs(context).forEach { worldDir ->
            dirsToScan.add(File(worldDir, BLUEPRINTS_DIR_NAME))
            dirsToScan.add(File(worldDir, BACKUPS_DIR_NAME))
            dirsToScan.add(worldDir)
        }

        dirsToScan.forEach { dir ->
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles()
                    ?.filter { it.isFile && it.name.endsWith(".zip", ignoreCase = true) }
                    ?.sortedByDescending { it.lastModified() }
                    ?.forEach { file ->
                        val canonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                        if (seen.add(canonical)) {
                            found.add(file)
                        }
                    }
            }
        }
        return found
    }

    private fun handleListBlueprintZips(context: Context): Pair<Boolean, String> {
        val zips = findAvailableZips(context)
        if (zips.isEmpty()) {
            val worldDir = resolveWritableWorldDir(context)
            val bpDir = File(worldDir, BLUEPRINTS_DIR_NAME)
            return true to "Belum ada file ZIP blueprint atau backup di ${bpDir.absolutePath}."
        }

        val summary = buildString {
            appendLine("Ditemukan ${zips.size} file ZIP:")
            zips.take(10).forEachIndexed { idx, zip ->
                val contents = ZipFolderHelper.listZipContents(zip.absolutePath)
                appendLine("${idx + 1}. ${zip.name} (${ZipFolderHelper.formatSize(zip.length())}) — ${contents.size} item")
                contents.take(5).forEach { entry ->
                    appendLine("   • $entry")
                }
                if (contents.size > 5) {
                    appendLine("   • ... +${contents.size - 5} item lainnya")
                }
            }
        }.trim()
        return true to summary
    }

    private fun handleMakeWorldFolder(context: Context, args: String): Pair<Boolean, String> {
        val json = parseJsonOrNull(args)
        val rawPath = (json?.let { it.optString("path", it.optString("name", "")) } ?: args).trim()
        if (rawPath.isBlank()) {
            return false to "Argumen path folder kosong. Contoh: makeWorldFolder dengan args 'blueprints/rumah'."
        }

        val worldDir = resolveWritableWorldDir(context)
        val targetDir = resolveSafeWorldTarget(worldDir, rawPath)
            ?: return false to "Path '$rawPath' ditolak karena keluar dari folder dunia block (${worldDir.absolutePath})."

        return if (ZipFolderHelper.createFolder(targetDir.absolutePath)) {
            true to "Folder dunia berhasil dibuat: ${targetDir.absolutePath}"
        } else {
            false to "Gagal membuat folder: ${targetDir.absolutePath}"
        }
    }

    private fun handleDeleteWorldFile(context: Context, args: String): Pair<Boolean, String> {
        val json = parseJsonOrNull(args)
        var rawPath = ""
        var confirmed = false

        when {
            json != null -> {
                rawPath = json.optString("path", json.optString("name", "")).trim()
                confirmed = json.optBoolean("confirm", false)
            }
            args.contains("\n") -> {
                val lines = args.lines().map { it.trim() }.filter { it.isNotEmpty() }
                rawPath = lines.firstOrNull().orEmpty()
                confirmed = lines.drop(1).any {
                    it.equals("confirm", ignoreCase = true) ||
                        it.equals("confirmed", ignoreCase = true) ||
                        it.equals("ya", ignoreCase = true) ||
                        it.equals("true", ignoreCase = true)
                }
            }
            args.startsWith("confirm:", ignoreCase = true) -> {
                rawPath = args.substringAfter(":").trim()
                confirmed = true
            }
            else -> {
                rawPath = args.trim()
                confirmed = false
            }
        }

        if (rawPath.isBlank()) {
            return false to "Argumen path kosong. Masukkan nama file/folder di dunia block yang ingin dihapus beserta konfirmasi."
        }

        val worldDir = resolveWritableWorldDir(context)
        val target = resolveSafeWorldTarget(worldDir, rawPath)
            ?: return false to "Path '$rawPath' ditolak karena keluar dari folder dunia block."

        if (target.canonicalPath == worldDir.canonicalPath) {
            return false to "Ditolak: tidak boleh menghapus root folder dunia block (${worldDir.absolutePath})."
        }

        if (!confirmed) {
            return false to "Konfirmasi diperlukan sebelum menghapus '${target.name}'. Ulangi dengan args: \"$rawPath\\nconfirm\" (atau JSON {\"path\":\"$rawPath\",\"confirm\":true})."
        }

        if (!target.exists()) {
            // Also check alternate known world dir (external vs internal)
            val altTarget = getKnownWorldDirs(context)
                .mapNotNull { dir -> resolveSafeWorldTarget(dir, rawPath) }
                .firstOrNull { it.exists() && it.canonicalPath !in getKnownWorldDirs(context).map { d -> d.canonicalPath } }
            if (altTarget == null) {
                return false to "File/folder tidak ditemukan di dunia block: $rawPath"
            }
            val deletedAlt = ZipFolderHelper.deletePath(altTarget.absolutePath)
            return if (deletedAlt) {
                true to "Berhasil dihapus dari dunia block: ${altTarget.absolutePath}"
            } else {
                false to "Gagal menghapus: ${altTarget.absolutePath}"
            }
        }

        val deleted = ZipFolderHelper.deletePath(target.absolutePath)
        return if (deleted) {
            true to "Berhasil dihapus dari dunia block: ${target.absolutePath}"
        } else {
            false to "Gagal menghapus: ${target.absolutePath}"
        }
    }

    private fun resolveSafeWorldTarget(worldDir: File, rawPath: String): File? {
        val candidate = File(rawPath).let { f ->
            if (f.isAbsolute) f else File(worldDir, rawPath)
        }
        return if (isWithinDir(candidate, worldDir)) candidate else null
    }

    fun verifySkillResult(
        context: Context,
        skill: Skill,
        stateBefore: String,
        stateAfter: String
    ): Boolean {
        if (stateBefore.isBlank() || stateAfter.isBlank()) {
            return true
        }
        return try {
            val before = JSONObject(stateBefore)
            val after = JSONObject(stateAfter)

            val invBefore = before.optJSONObject("steve")?.optJSONObject("inventory")
            val invAfter = after.optJSONObject("steve")?.optJSONObject("inventory")
            val posBefore = before.optJSONObject("steve")?.optJSONObject("pos")
            val posAfter = after.optJSONObject("steve")?.optJSONObject("pos")
            val totalBefore = before.optJSONObject("world")?.optInt("totalBlocks", -1) ?: -1
            val totalAfter = after.optJSONObject("world")?.optInt("totalBlocks", -1) ?: -1

            val skillHint = "${skill.id} ${skill.name} ${skill.description}".lowercase(Locale.ROOT)
            val moved = posChanged(posBefore, posAfter)
            val blocksChanged = totalBefore != totalAfter && totalBefore >= 0 && totalAfter >= 0

            when {
                skillHint.contains("iron") || skillHint.contains("besi") -> {
                    val iBefore = invBefore?.optInt("iron_ore", 0) ?: 0
                    val iAfter = invAfter?.optInt("iron_ore", 0) ?: 0
                    iAfter > iBefore || blocksChanged
                }
                skillHint.contains("village") || skillHint.contains("desa") || skillHint.contains("explore") -> {
                    moved || stateBefore != stateAfter
                }
                skillHint.contains("wood") || skillHint.contains("kayu") -> {
                    val wBefore = invBefore?.optInt("wood", 0) ?: 0
                    val wAfter = invAfter?.optInt("wood", 0) ?: 0
                    wAfter > wBefore || blocksChanged
                }
                skillHint.contains("stone") || skillHint.contains("batu") -> {
                    val sBefore = invBefore?.optInt("stone", 0) ?: 0
                    val sAfter = invAfter?.optInt("stone", 0) ?: 0
                    sAfter > sBefore || blocksChanged
                }
                skillHint.contains("mine") || skillHint.contains("tambang") -> {
                    inventoryIncreased(invBefore, invAfter) || blocksChanged
                }
                skillHint.contains("place") || skillHint.contains("build") || skillHint.contains("rumah") || skillHint.contains("house") -> {
                    blocksChanged || inventoryDecreased(invBefore, invAfter)
                }
                skillHint.contains("craft") || skillHint.contains("pickaxe") -> {
                    inventoryChanged(invBefore, invAfter)
                }
                skillHint.contains("attack") || skillHint.contains("zombie") || skillHint.contains("serang") -> {
                    zombieDamagedOrDefeated(before, after) || moved
                }
                else -> {
                    moved || blocksChanged || inventoryChanged(invBefore, invAfter) || stateBefore != stateAfter
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "verifySkillResult parse error: ${t.message}")
            stateBefore != stateAfter
        }
    }

    private fun posChanged(a: JSONObject?, b: JSONObject?): Boolean {
        if (a == null || b == null) return false
        return a.optInt("x") != b.optInt("x") ||
            a.optInt("y") != b.optInt("y") ||
            a.optInt("z") != b.optInt("z")
    }

    private fun inventoryKeys(a: JSONObject?, b: JSONObject?): Set<String> {
        val keys = mutableSetOf<String>()
        a?.keys()?.forEach { keys.add(it) }
        b?.keys()?.forEach { keys.add(it) }
        return keys
    }

    private fun inventoryIncreased(before: JSONObject?, after: JSONObject?): Boolean {
        return inventoryKeys(before, after).any { key ->
            (after?.optInt(key, 0) ?: 0) > (before?.optInt(key, 0) ?: 0)
        }
    }

    private fun inventoryDecreased(before: JSONObject?, after: JSONObject?): Boolean {
        return inventoryKeys(before, after).any { key ->
            (after?.optInt(key, 0) ?: 0) < (before?.optInt(key, 0) ?: 0)
        }
    }

    private fun inventoryChanged(before: JSONObject?, after: JSONObject?): Boolean {
        return inventoryKeys(before, after).any { key ->
            (after?.optInt(key, 0) ?: 0) != (before?.optInt(key, 0) ?: 0)
        }
    }

    private fun zombieDamagedOrDefeated(before: JSONObject, after: JSONObject): Boolean {
        val entBefore = before.optJSONArray("entities")
        val entAfter = after.optJSONArray("entities")
        val lenBefore = entBefore?.length() ?: 0
        val lenAfter = entAfter?.length() ?: 0
        if (lenAfter < lenBefore) return true
        if (lenBefore > 0 && lenAfter > 0) {
            val hpBefore = entBefore?.optJSONObject(0)?.optInt("health", 0) ?: 0
            val hpAfter = entAfter?.optJSONObject(0)?.optInt("health", 0) ?: 0
            if (hpAfter < hpBefore) return true
        }
        return false
    }
}
