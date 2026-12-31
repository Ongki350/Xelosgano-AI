package com.example.ai

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.example.ai.kotensor.otaktiru.OtakTiruDataset
import com.example.ai.kotensor.otaktiru.OtakTiruFitur
import com.example.ai.kotensor.otaktiru.OtakTiruStateHolder
import com.example.ai.kotensor.otaktiru.OtakTiruTrainer
import com.example.ai.minecraft120.Minecraft120Bot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object AgentToolExecutor {
    private val DANGEROUS_SHELL_REGEX = Regex("""\b(rm|dd|format|mkfs)\b""", RegexOption.IGNORE_CASE)
    private const val AGENT_NOTIFICATION_CHANNEL_ID = "xelosgano_agent_notifications"
    private const val AGENT_NOTIFICATION_CHANNEL_NAME = "Xelosgano Agent Notifications"

    private val READ_ONLY_TOOLS = setOf(
        "read_file",
        "glob",
        "grep",
        "list_dir",
        "fetch_url",
        "web_search",
        "load_skill",
        "list_skills",
        "get_device_info",
        "clipboard_get",
        "screen_dump",
        "get_file_info",
        "find_files",
        "read_lines",
        "get_env",
        "list_processes",
        "get_network_info",
        "get_installed_apps",
        "recall",
        "list_zip"
    )

    private val SAFE_MODE_CONFIRM_TOOLS = setOf(
        "delete_file",
        "delete_path",
        "kill_process",
        "truncate_file"
    )

    fun isReadOnlyTool(toolName: String): Boolean {
        return toolName.trim().lowercase() in READ_ONLY_TOOLS
    }

    fun isDangerousShellCommand(args: String): Boolean {
        return DANGEROUS_SHELL_REGEX.containsMatchIn(args)
    }

    fun requiresSafeModeConfirmation(toolName: String, args: String): Boolean {
        val normalized = toolName.trim().lowercase()
        return normalized in SAFE_MODE_CONFIRM_TOOLS ||
            (normalized == "run_shell" && isDangerousShellCommand(args))
    }

    @JvmOverloads
    fun executeTool(
        toolName: String,
        args: String,
        context: Context,
        toolMode: String? = null
    ): String {
        return runBlocking {
            executeToolAsync(toolName, args, context, toolMode = toolMode)
        }
    }

    @JvmOverloads
    suspend fun executeToolAsync(
        toolName: String,
        args: String,
        context: Context,
        preferCloudSubagent: Boolean = false,
        toolMode: String? = null
    ): String {
        val normalizedName = toolName.trim().lowercase()
        val trimmedArgs = args.trim()
        if (!toolMode.isNullOrBlank()) {
            val allowedTools = SettingsRepository.getToolListForMode(toolMode)
            if (normalizedName !in allowedTools) {
                val modeDisplay = DeviceCapabilityDetector.getModeDisplayName(toolMode)
                return "Error: Tool tidak tersedia di mode [$modeDisplay]. Naikkan mode di Pengaturan Lanjutan atau pilih 'Auto'."
            }
        }
        return when (normalizedName) {
            "read_file" -> withContext(Dispatchers.IO) { executeReadFile(trimmedArgs) }
            "write_file" -> withContext(Dispatchers.IO) { executeWriteFile(trimmedArgs, context) }
            "edit_file" -> withContext(Dispatchers.IO) { executeEditFile(trimmedArgs, context) }
            "glob" -> withContext(Dispatchers.IO) { executeGlob(trimmedArgs) }
            "grep" -> withContext(Dispatchers.IO) { executeGrep(trimmedArgs) }
            "list_dir" -> withContext(Dispatchers.IO) { executeListDir(trimmedArgs) }
            "web_search" -> executeWebSearch(trimmedArgs)
            "fetch_url" -> withContext(Dispatchers.IO) { executeFetchUrl(trimmedArgs) }
            "run_python" -> withContext(Dispatchers.IO) { executeRunPython(trimmedArgs, context) }
            "run_js" -> withContext(Dispatchers.IO) { executeRunJs(trimmedArgs) }
            "run_shell" -> withContext(Dispatchers.IO) { executeRunShell(trimmedArgs) }
            "extract_zip" -> withContext(Dispatchers.IO) { executeExtractZip(trimmedArgs) }
            "load_skill" -> withContext(Dispatchers.IO) { executeLoadSkill(trimmedArgs) }
            "spawn_subagent" -> AgentSubagentRunner.runSubagent(trimmedArgs, context, preferCloudSubagent)
            "list_skills" -> withContext(Dispatchers.IO) { executeListSkills() }
            "run_node" -> withContext(Dispatchers.IO) { executeRunNode(trimmedArgs) }
            "curl_download" -> withContext(Dispatchers.IO) { executeCurlDownload(trimmedArgs) }
            "install_pkg" -> withContext(Dispatchers.IO) { executeInstallPkg(trimmedArgs) }
            "get_device_info" -> withContext(Dispatchers.IO) { RootShellExecutor.getDeviceInfo() }
            "send_intent" -> withContext(Dispatchers.IO) { executeSendIntent(trimmedArgs) }
            "screenshot" -> withContext(Dispatchers.IO) { executeScreenshot(trimmedArgs) }
            "notify" -> withContext(Dispatchers.IO) { executeNotify(trimmedArgs, context) }
            "clipboard_get" -> executeClipboardGet(context)
            "clipboard_set" -> executeClipboardSet(trimmedArgs, context)
            "screen_dump" -> withContext(Dispatchers.IO) { RootShellExecutor.dumpScreen() }
            "tap" -> withContext(Dispatchers.IO) { executeTap(trimmedArgs) }
            "swipe" -> withContext(Dispatchers.IO) { executeSwipe(trimmedArgs) }
            "zip_files" -> withContext(Dispatchers.IO) { executeZipFiles(trimmedArgs) }
            "unzip_file" -> withContext(Dispatchers.IO) { executeUnzipFile(trimmedArgs) }
            "mkdir" -> withContext(Dispatchers.IO) { executeMkdir(trimmedArgs) }
            "delete_file" -> withContext(Dispatchers.IO) { executeDeleteFile(trimmedArgs) }
            "move_file" -> withContext(Dispatchers.IO) { executeMoveFile(trimmedArgs) }
            "copy_file" -> withContext(Dispatchers.IO) { executeCopyFile(trimmedArgs) }
            "get_file_info" -> withContext(Dispatchers.IO) { executeGetFileInfo(trimmedArgs) }
            "find_files" -> withContext(Dispatchers.IO) { executeFindFiles(trimmedArgs) }
            "read_lines" -> withContext(Dispatchers.IO) { executeReadLines(trimmedArgs) }
            "append_file" -> withContext(Dispatchers.IO) { executeAppendFile(trimmedArgs) }
            "truncate_file" -> withContext(Dispatchers.IO) { executeTruncateFile(trimmedArgs) }
            "http_post" -> withContext(Dispatchers.IO) { executeHttpPost(trimmedArgs) }
            "get_env" -> withContext(Dispatchers.IO) { executeGetEnv(trimmedArgs) }
            "list_processes" -> withContext(Dispatchers.IO) { RootShellExecutor.listProcesses() }
            "kill_process" -> withContext(Dispatchers.IO) { executeKillProcess(trimmedArgs) }
            "get_network_info" -> withContext(Dispatchers.IO) { RootShellExecutor.getNetworkInfo() }
            "vibrate" -> withContext(Dispatchers.IO) { executeVibrate(trimmedArgs, context) }
            "toast" -> executeToast(trimmedArgs, context)
            "open_app" -> withContext(Dispatchers.IO) { executeOpenApp(trimmedArgs) }
            "get_installed_apps" -> withContext(Dispatchers.IO) { RootShellExecutor.getInstalledApps() }
            "remember" -> withContext(Dispatchers.IO) { executeRemember(trimmedArgs, context) }
            "recall" -> withContext(Dispatchers.IO) { executeRecall(trimmedArgs, context) }
            "make_folder" -> withContext(Dispatchers.IO) { executeMakeFolderTool(trimmedArgs) }
            "zip_create" -> withContext(Dispatchers.IO) { executeZipCreateTool(trimmedArgs) }
            "zip_extract" -> withContext(Dispatchers.IO) { executeZipExtractTool(trimmedArgs) }
            "list_zip" -> withContext(Dispatchers.IO) { executeListZipTool(trimmedArgs) }
            "delete_path" -> withContext(Dispatchers.IO) { executeDeletePathTool(trimmedArgs) }
            "otak_tiru_train" -> withContext(Dispatchers.IO) { executeOtakTiruTrain(trimmedArgs, context) }
            "otak_tiru_predict" -> withContext(Dispatchers.IO) { executeOtakTiruPredict(trimmedArgs) }
            else -> "Error: Tool '$toolName' tidak dikenali. Gunakan tool yang terdaftar pada daftar tools Agent."
        }
    }

    private fun executeReadFile(rawArgs: String): String {
        val path = rawArgs.lineSequence()
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.removeSurrounding("`")
            ?.removeSurrounding("\"")
            ?.trim()
            .orEmpty()

        if (path.isEmpty()) {
            return "Error: Path file untuk read_file kosong."
        }

        try {
            val localFile = File(path)
            if (localFile.exists() && localFile.isFile && localFile.canRead()) {
                return localFile.readText(Charsets.UTF_8)
            }
        } catch (_: Throwable) {
        }

        return RootShellExecutor.readFile(path)
    }

    private fun executeWriteFile(rawArgs: String, context: Context): String {
        if (rawArgs.isBlank()) {
            return "Error: Argumen write_file kosong. Gunakan format: path\\n---\\ncontent"
        }

        val normalized = rawArgs.replace("\r\n", "\n")
        val separatorMatch = Regex("""\n---\n|\n---\s*$|^---\n""").find(normalized)
        val path: String
        val rawContent: String

        if (separatorMatch != null) {
            path = normalized.substring(0, separatorMatch.range.first)
                .lineSequence()
                .firstOrNull { it.isNotBlank() }
                ?.trim()
                ?.removeSurrounding("`")
                ?.removeSurrounding("\"")
                ?.trim()
                .orEmpty()
            rawContent = normalized.substring(separatorMatch.range.last + 1)
        } else {
            val lines = normalized.lines()
            path = lines.firstOrNull()?.trim()?.removeSurrounding("`")?.removeSurrounding("\"")?.trim().orEmpty()
            rawContent = if (lines.size > 1) lines.drop(1).joinToString("\n") else ""
        }

        if (path.isEmpty()) {
            return "Error: Path file tujuan untuk write_file tidak valid."
        }

        val content = stripOptionalCodeFence(rawContent)
        return writeTextToPath(path, content, context)
    }

    private fun writeTextToPath(path: String, content: String, context: Context): String {
        if (path.startsWith(context.filesDir.absolutePath) || path.startsWith(context.cacheDir.absolutePath)) {
            return try {
                val target = File(path)
                target.parentFile?.mkdirs()
                target.writeText(content, Charsets.UTF_8)
                "Berhasil menulis file '$path' (${content.length} karakter)."
            } catch (t: Throwable) {
                "Error: Gagal menulis file '$path': ${t.message}"
            }
        }

        val rootResult = RootShellExecutor.writeFile(path, content)
        if (!rootResult.startsWith("Error:", ignoreCase = true)) {
            return if (rootResult.contains("berhasil", ignoreCase = true) || rootResult.isBlank()) {
                "Berhasil menulis file '$path' (${content.length} karakter)."
            } else {
                rootResult
            }
        }

        return try {
            val target = File(path)
            target.parentFile?.mkdirs()
            target.writeText(content, Charsets.UTF_8)
            "Berhasil menulis file '$path' (${content.length} karakter)."
        } catch (_: Throwable) {
            rootResult
        }
    }

    /**
     * Format argumen edit_file yang didukung:
     * 1) Multi-blok `---`:
     *    /path/to/file.py
     *    REPLACE 12   (atau INSERT 12 / DELETE 12 / REPLACE 10-14)
     *    ---
     *    <isi baris baru>
     * 2) 4-bagian dipisah `---`:
     *    /path/to/file.py
     *    ---
     *    replace|insert|delete
     *    ---
     *    12
     *    ---
     *    <isi baris baru>
     * 3) JSON:
     *    {"path": "...", "mode": "replace|insert|delete", "line": 12, "content": "..."}
     */
    private fun executeEditFile(rawArgs: String, context: Context): String {
        if (rawArgs.isBlank()) {
            return "Error: Argumen edit_file kosong. Format: path\\nREPLACE 12\\n---\\nkonten_baru"
        }

        val normalized = rawArgs.replace("\r\n", "\n").trim()
        var path = ""
        var mode = ""
        var startLine = -1
        var endLine = -1
        var content = ""

        if (normalized.startsWith("{")) {
            try {
                val obj = JSONObject(normalized)
                path = obj.optString("path", obj.optString("file", "")).trim()
                mode = obj.optString("mode", obj.optString("action", "replace")).trim().lowercase()
                startLine = obj.optInt("line", obj.optInt("lineNumber", -1))
                endLine = obj.optInt("endLine", startLine)
                content = obj.optString("content", obj.optString("newContent", ""))
            } catch (t: Throwable) {
                return "Error: JSON edit_file tidak valid: ${t.message}"
            }
        } else {
            val blocks = normalized.split(Regex("""\n---\n"""))
            if (blocks.size >= 4) {
                path = blocks[0].trim().removeSurrounding("`").removeSurrounding("\"")
                mode = blocks[1].trim().lowercase()
                val lineSpec = blocks[2].trim()
                val parsedRange = parseLineRange(lineSpec)
                startLine = parsedRange.first
                endLine = parsedRange.second
                content = stripOptionalCodeFence(blocks.drop(3).joinToString("\n---\n"))
            } else {
                val header = blocks[0].lines().map { it.trim() }.filter { it.isNotEmpty() }
                if (header.isEmpty()) {
                    return "Error: Header edit_file tidak lengkap."
                }
                path = header[0].removeSurrounding("`").removeSurrounding("\"")
                val actionLine = header.getOrElse(1) { "" }
                val actionMatch = Regex("""^(replace|insert|delete)\s+(\d+(?:\s*-\s*\d+)?)$""", RegexOption.IGNORE_CASE)
                    .find(actionLine)
                if (actionMatch != null) {
                    mode = actionMatch.groupValues[1].lowercase()
                    val parsedRange = parseLineRange(actionMatch.groupValues[2])
                    startLine = parsedRange.first
                    endLine = parsedRange.second
                } else {
                    for (line in header.drop(1)) {
                        when {
                            line.startsWith("MODE:", ignoreCase = true) -> mode = line.substringAfter(":").trim().lowercase()
                            line.startsWith("LINE:", ignoreCase = true) -> {
                                val r = parseLineRange(line.substringAfter(":").trim())
                                startLine = r.first
                                endLine = r.second
                            }
                        }
                    }
                }
                content = if (blocks.size >= 2) {
                    stripOptionalCodeFence(blocks.drop(1).joinToString("\n---\n"))
                } else {
                    ""
                }
            }
        }

        if (path.isBlank()) {
            return "Error: Path file untuk edit_file kosong."
        }
        if (mode !in setOf("replace", "insert", "delete")) {
            return "Error: Mode edit_file harus 'replace', 'insert', atau 'delete' (diterima: '$mode')."
        }
        if (startLine < 1) {
            return "Error: Nomor baris edit_file harus >= 1 (diterima: $startLine)."
        }

        val currentText = executeReadFile(path)
        if (currentText.startsWith("Error:", ignoreCase = true)) {
            return currentText
        }

        val lines = if (currentText.isEmpty()) mutableListOf() else currentText.replace("\r\n", "\n").lines().toMutableList()
        val newLines = if (content.isEmpty()) emptyList() else content.replace("\r\n", "\n").lines()

        when (mode) {
            "replace" -> {
                if (lines.isEmpty()) {
                    return "Error: File '$path' kosong sehingga baris $startLine tidak dapat diganti."
                }
                val fromIdx = (startLine - 1).coerceIn(0, lines.size - 1)
                val toIdx = ((if (endLine >= startLine) endLine else startLine) - 1).coerceIn(fromIdx, lines.size - 1)
                for (i in toIdx downTo fromIdx) {
                    lines.removeAt(i)
                }
                lines.addAll(fromIdx, newLines)
            }
            "insert" -> {
                val insertIdx = (startLine - 1).coerceIn(0, lines.size)
                lines.addAll(insertIdx, newLines)
            }
            "delete" -> {
                if (lines.isEmpty() || startLine > lines.size) {
                    return "Error: Baris $startLine tidak ada di '$path' (total ${lines.size} baris)."
                }
                val fromIdx = (startLine - 1).coerceIn(0, lines.size - 1)
                val toIdx = ((if (endLine >= startLine) endLine else startLine) - 1).coerceIn(fromIdx, lines.size - 1)
                for (i in toIdx downTo fromIdx) {
                    lines.removeAt(i)
                }
            }
        }

        val updatedText = lines.joinToString("\n")
        val writeRes = writeTextToPath(path, updatedText, context)
        return if (writeRes.startsWith("Error:", ignoreCase = true)) {
            writeRes
        } else {
            "Berhasil edit_file ($mode baris $startLine${if (endLine > startLine) "-$endLine" else ""}) pada '$path'. Total baris kini: ${lines.size}."
        }
    }

    private fun parseLineRange(spec: String): Pair<Int, Int> {
        val parts = spec.split("-").mapNotNull { it.trim().toIntOrNull() }
        return when {
            parts.isEmpty() -> -1 to -1
            parts.size == 1 -> parts[0] to parts[0]
            else -> parts[0] to maxOf(parts[0], parts[1])
        }
    }

    private fun executeGlob(rawArgs: String): String {
        if (rawArgs.isBlank()) {
            return "Error: Pattern glob kosong. Contoh: *.apk atau /sdcard\\n---\\n*.py"
        }

        val normalized = rawArgs.replace("\r\n", "\n").trim()
        val searchDir: String
        val pattern: String

        when {
            normalized.contains("\n---\n") -> {
                val parts = normalized.split("\n---\n", limit = 2)
                searchDir = parts[0].trim().removeSurrounding("`").removeSurrounding("\"").ifBlank { "/sdcard" }
                pattern = parts[1].trim().removeSurrounding("`").removeSurrounding("\"")
            }
            normalized.lines().size >= 2 -> {
                val lines = normalized.lines().map { it.trim().removeSurrounding("`").removeSurrounding("\"") }.filter { it.isNotEmpty() }
                searchDir = lines[0].ifBlank { "/sdcard" }
                pattern = lines[1]
            }
            else -> {
                val single = normalized.removeSurrounding("`").removeSurrounding("\"").trim()
                if (single.contains("/") && !single.startsWith("*")) {
                    val lastSlash = single.lastIndexOf('/')
                    searchDir = single.substring(0, lastSlash).ifBlank { "/" }
                    pattern = single.substring(lastSlash + 1).ifBlank { "*" }
                } else {
                    searchDir = "/sdcard"
                    pattern = single
                }
            }
        }

        if (pattern.isBlank()) {
            return "Error: Pattern glob tidak valid."
        }

        val escapedDir = searchDir.replace("\"", "\\\"")
        val escapedPattern = pattern.replace("\"", "\\\"")
        val cmd = "find \"$escapedDir\" -name \"$escapedPattern\" 2>/dev/null | head -n 100"
        val shellOut = RootShellExecutor.executeBatch(listOf(cmd))
        if (!shellOut.startsWith("Error:", ignoreCase = true) &&
            !shellOut.contains("Perintah berhasil dieksekusi tanpa output", ignoreCase = true)
        ) {
            return shellOut
        }

        return try {
            val root = File(searchDir)
            if (!root.exists()) return "Tidak ada file yang cocok dengan '$pattern' di '$searchDir'."
            val regex = globPatternToRegex(pattern)
            val matched = root.walkTopDown()
                .maxDepth(8)
                .filter { it.isFile && regex.matches(it.name) }
                .take(100)
                .map { it.absolutePath }
                .toList()
            if (matched.isEmpty()) {
                "Tidak ada file yang cocok dengan '$pattern' di '$searchDir'."
            } else {
                matched.joinToString("\n")
            }
        } catch (_: Throwable) {
            if (shellOut.contains("Perintah berhasil dieksekusi tanpa output", ignoreCase = true)) {
                "Tidak ada file yang cocok dengan '$pattern' di '$searchDir'."
            } else {
                shellOut
            }
        }
    }

    private fun globPatternToRegex(glob: String): Regex {
        val sb = StringBuilder("^")
        for (ch in glob) {
            when (ch) {
                '*' -> sb.append(".*")
                '?' -> sb.append('.')
                '.', '(', ')', '+', '|', '^', '$', '@', '%' -> sb.append('\\').append(ch)
                else -> sb.append(ch)
            }
        }
        sb.append('$')
        return Regex(sb.toString(), RegexOption.IGNORE_CASE)
    }

    private fun executeGrep(rawArgs: String): String {
        if (rawArgs.isBlank()) {
            return "Error: Pattern grep kosong. Contoh: def main\\n---\\n/sdcard/project"
        }

        val normalized = rawArgs.replace("\r\n", "\n").trim()
        val pattern: String
        val targetPath: String

        when {
            normalized.contains("\n---\n") -> {
                val parts = normalized.split("\n---\n", limit = 2)
                pattern = parts[0].trim().removeSurrounding("`")
                targetPath = parts[1].trim().removeSurrounding("`").removeSurrounding("\"").ifBlank { "/sdcard" }
            }
            normalized.lines().size >= 2 -> {
                val lines = normalized.lines().map { it.trim() }.filter { it.isNotEmpty() }
                pattern = lines[0].removeSurrounding("`")
                targetPath = lines[1].removeSurrounding("`").removeSurrounding("\"").ifBlank { "/sdcard" }
            }
            else -> {
                pattern = normalized.removeSurrounding("`").removeSurrounding("\"")
                targetPath = "/sdcard"
            }
        }

        if (pattern.isBlank()) {
            return "Error: Pattern regex grep kosong."
        }

        val escapedPattern = pattern.replace("'", "'\\''")
        val escapedPath = targetPath.replace("\"", "\\\"")
        val cmd = "grep -rnE -- '$escapedPattern' \"$escapedPath\" 2>/dev/null | head -n 100"
        val shellOut = RootShellExecutor.executeBatch(listOf(cmd))
        if (!shellOut.startsWith("Error", ignoreCase = true) &&
            !shellOut.contains("Perintah berhasil dieksekusi tanpa output", ignoreCase = true)
        ) {
            return shellOut
        }

        return try {
            val target = File(targetPath)
            if (!target.exists() || !target.canRead()) {
                return if (shellOut.contains("Perintah berhasil dieksekusi tanpa output", ignoreCase = true)) {
                    "Tidak ditemukan kecocokan untuk '$pattern' di '$targetPath'."
                } else {
                    shellOut
                }
            }
            val regex = Regex(pattern)
            val hits = mutableListOf<String>()
            val files = if (target.isFile) sequenceOf(target) else target.walkTopDown().maxDepth(6).filter { it.isFile && it.length() < 2_000_000L }
            for (file in files) {
                if (hits.size >= 100) break
                try {
                    file.useLines(Charsets.UTF_8) { seq ->
                        seq.forEachIndexed { idx, line ->
                            if (hits.size < 100 && regex.containsMatchIn(line)) {
                                hits.add("${file.absolutePath}:${idx + 1}:$line")
                            }
                        }
                    }
                } catch (_: Throwable) {
                }
            }
            if (hits.isEmpty()) {
                "Tidak ditemukan kecocokan untuk '$pattern' di '$targetPath'."
            } else {
                hits.joinToString("\n")
            }
        } catch (t: Throwable) {
            "Error: Gagal grep '$pattern': ${t.message ?: shellOut}"
        }
    }

    private fun executeListDir(rawArgs: String): String {
        val path = rawArgs.lineSequence()
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.removeSurrounding("`")
            ?.removeSurrounding("\"")
            ?.ifBlank { "/sdcard" }
            ?: "/sdcard"

        val escapedPath = path.replace("\"", "\\\"")
        val shellOut = RootShellExecutor.executeBatch(listOf("ls -la \"$escapedPath\""))
        if (!shellOut.startsWith("Error:", ignoreCase = true)) {
            return shellOut
        }

        return try {
            val dir = File(path)
            if (!dir.exists() || !dir.isDirectory || !dir.canRead()) {
                return shellOut
            }
            val entries = dir.listFiles()?.sortedBy { it.name }.orEmpty()
            if (entries.isEmpty()) {
                "Direktori '$path' kosong."
            } else {
                entries.joinToString("\n") { f ->
                    val kind = if (f.isDirectory) "d" else "-"
                    "$kind ${f.length()} ${f.name}"
                }
            }
        } catch (_: Throwable) {
            shellOut
        }
    }

    private suspend fun executeWebSearch(rawArgs: String): String {
        val query = rawArgs.trim().removeSurrounding("`").removeSurrounding("\"")
        if (query.isBlank()) {
            return "Error: Query pencarian web_search kosong."
        }
        return try {
            val result = WebSearchRepository.search(query, maxResults = 6)
            if (result.contextText.isNotBlank()) {
                val sourcesText = if (result.sources.isNotEmpty()) {
                    "\n\nSumber URL:\n" + result.sources.joinToString("\n") { "- ${it.title}: ${it.url}" }
                } else {
                    ""
                }
                result.contextText + sourcesText
            } else {
                val encoded = java.net.URLEncoder.encode(query, "UTF-8")
                val curlOut = withContext(Dispatchers.IO) {
                    RootShellExecutor.executeBatch(
                        listOf("curl -sL --max-time 10 \"https://html.duckduckgo.com/html/?q=$encoded\" | head -c 4000")
                    )
                }
                if (curlOut.isNotBlank() && !curlOut.startsWith("Error:", ignoreCase = true)) {
                    stripHtmlTags(curlOut).take(3000).ifBlank {
                        "Tidak ada hasil pencarian untuk '$query'."
                    }
                } else {
                    "Tidak ditemukan hasil pencarian internet untuk '$query'."
                }
            }
        } catch (t: Throwable) {
            "Error: Gagal melakukan web_search '$query': ${t.message}"
        }
    }

    private fun executeFetchUrl(rawArgs: String): String {
        val urlStr = rawArgs.lineSequence()
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.removeSurrounding("`")
            ?.removeSurrounding("\"")
            ?.trim()
            .orEmpty()

        if (urlStr.isEmpty() || (!urlStr.startsWith("http://", ignoreCase = true) && !urlStr.startsWith("https://", ignoreCase = true))) {
            return "Error: URL tidak valid ('$urlStr'). Harus diawali http:// atau https://."
        }

        var connection: HttpURLConnection? = null
        return try {
            val url = URL(urlStr)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10000
                readTimeout = 10000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android 13; Mobile)")
                setRequestProperty("Accept", "text/html,application/json,text/plain,*/*")
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else (connection.errorStream ?: connection.inputStream)
            val body = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (code !in 200..299) {
                return "Error: HTTP $code saat mengambil '$urlStr': ${body.take(500)}"
            }

            val contentType = connection.contentType.orEmpty()
            val readable = if (contentType.contains("html", ignoreCase = true) || body.trimStart().startsWith("<")) {
                stripHtmlTags(body)
            } else {
                body
            }
            if (readable.length > 6000) {
                readable.take(6000) + "\n... [konten URL dipotong, total ${readable.length} karakter]"
            } else {
                readable
            }
        } catch (t: Throwable) {
            "Error: Gagal mengambil URL '$urlStr': ${t.message}"
        } finally {
            try {
                connection?.disconnect()
            } catch (_: Throwable) {
            }
        }
    }

    private fun stripHtmlTags(rawHtml: String): String {
        return rawHtml
            .replace(Regex("""<script[\s\S]*?</script>""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""<style[\s\S]*?</style>""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""<[^>]+>"""), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("""[ \t]+"""), " ")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
    }

    private fun executeRunPython(rawArgs: String, context: Context): String {
        if (rawArgs.isBlank()) {
            return "Error: Kode atau path Python untuk run_python kosong."
        }

        val cleaned = stripOptionalCodeFence(rawArgs.trim())
        val isSingleLine = !cleaned.contains("\n")
        val candidatePath = cleaned.removeSurrounding("`").removeSurrounding("\"").trim()

        if (isSingleLine && candidatePath.endsWith(".py", ignoreCase = true)) {
            val existsLocally = try {
                File(candidatePath).let { it.exists() && it.isFile }
            } catch (_: Throwable) {
                false
            }
            val existsViaRoot = if (!existsLocally) {
                val escaped = candidatePath.replace("'", "'\\''")
                RootShellExecutor.execute("test -f '$escaped' && echo EXISTS", 5L).trim() == "EXISTS"
            } else {
                true
            }

            if (existsViaRoot) {
                val escaped = candidatePath.replace("'", "'\\''")
                val workingDir = File(candidatePath).parent?.takeIf { it.isNotBlank() } ?: "/sdcard"
                val escapedDir = workingDir.replace("\"", "\\\"")
                return RootShellExecutor.executeBatch(
                    listOf(
                        "mkdir -p \"$escapedDir\" && cd \"$escapedDir\"",
                        "python3 '$escaped'"
                    )
                )
            }
        }

        val workingDir = if (context.filesDir.exists()) "/sdcard" else "/tmp"
        return RootShellExecutor.executePythonCode(cleaned, workingDir)
    }

    private fun executeRunJs(rawArgs: String): String {
        if (rawArgs.isBlank()) {
            return "Error: Kode atau path JavaScript untuk run_js kosong."
        }

        val cleaned = stripOptionalCodeFence(rawArgs.trim())
        val isSingleLine = !cleaned.contains("\n")
        val candidatePath = cleaned.removeSurrounding("`").removeSurrounding("\"").trim()
        val nodeCheckCmd = "NODE_BIN=$(command -v node || echo /data/data/com.termux/files/usr/bin/node); if [ ! -x \"\$NODE_BIN\" ]; then echo 'Error: Node.js tidak tersedia di Termux/sistem.'; exit 127; fi"

        if (isSingleLine && candidatePath.endsWith(".js", ignoreCase = true)) {
            val escaped = candidatePath.replace("'", "'\\''")
            val workingDir = File(candidatePath).parent?.takeIf { it.isNotBlank() } ?: "/sdcard"
            val escapedDir = workingDir.replace("\"", "\\\"")
            return RootShellExecutor.executeBatch(
                listOf(
                    nodeCheckCmd,
                    "mkdir -p \"$escapedDir\" && cd \"$escapedDir\"",
                    "\"\$NODE_BIN\" '$escaped'"
                )
            )
        }

        val tempJsPath = "/sdcard/xelosgano_tmp_script.js"
        val writeOut = RootShellExecutor.writeFile(tempJsPath, cleaned)
        if (writeOut.startsWith("Error:", ignoreCase = true)) {
            return writeOut
        }
        return try {
            RootShellExecutor.executeBatch(
                listOf(
                    nodeCheckCmd,
                    "cd /sdcard",
                    "\"\$NODE_BIN\" '$tempJsPath'"
                )
            )
        } finally {
            try {
                RootShellExecutor.execute("rm -f '$tempJsPath'", 10L)
            } catch (_: Throwable) {
            }
        }
    }

    private fun executeRunShell(rawArgs: String): String {
        if (rawArgs.isBlank()) {
            return "Error: Perintah shell kosong."
        }

        val cleaned = stripOptionalCodeFence(rawArgs.trim())
        if (cleaned.contains("uiautomator dump", ignoreCase = true) && !cleaned.contains("\n")) {
            return RootShellExecutor.dumpScreen()
        }

        return RootShellExecutor.executeBatch(listOf(cleaned))
    }

    private fun executeExtractZip(rawArgs: String): String {
        if (rawArgs.isBlank()) {
            return "Error: Path file ZIP untuk extract_zip kosong."
        }

        val normalized = rawArgs.replace("\r\n", "\n").trim()
        val zipPath: String
        val destFolder: String

        when {
            normalized.contains("\n---\n") -> {
                val parts = normalized.split("\n---\n", limit = 2)
                zipPath = parts[0].trim().removeSurrounding("`").removeSurrounding("\"").trim()
                destFolder = parts[1].trim().removeSurrounding("`").removeSurrounding("\"").trim()
            }
            normalized.contains("->") -> {
                val parts = normalized.split("->", limit = 2)
                zipPath = parts[0].trim().removeSurrounding("`").removeSurrounding("\"").trim()
                destFolder = parts[1].trim().removeSurrounding("`").removeSurrounding("\"").trim()
            }
            normalized.lines().size >= 2 -> {
                val lines = normalized.lines().map { it.trim().removeSurrounding("`").removeSurrounding("\"") }.filter { it.isNotEmpty() }
                zipPath = lines.getOrElse(0) { "" }
                destFolder = lines.getOrElse(1) { "" }
            }
            else -> {
                val single = normalized.removeSurrounding("`").removeSurrounding("\"").trim()
                zipPath = single
                val zipFile = File(single)
                val parent = zipFile.parent ?: "/sdcard"
                destFolder = "$parent/${zipFile.nameWithoutExtension.ifBlank { "extracted" }}"
            }
        }

        if (zipPath.isEmpty()) {
            return "Error: Path file ZIP tidak valid."
        }
        val finalDest = destFolder.ifBlank {
            val zipFile = File(zipPath)
            "${zipFile.parent ?: "/sdcard"}/${zipFile.nameWithoutExtension.ifBlank { "extracted" }}"
        }

        val shellResult = RootShellExecutor.extractZip(zipPath, finalDest)
        if (!shellResult.startsWith("Error:", ignoreCase = true)) {
            return shellResult
        }

        return try {
            val src = File(zipPath)
            if (!src.exists() || !src.canRead()) {
                return shellResult
            }
            val destDir = File(finalDest)
            if (!destDir.exists()) destDir.mkdirs()
            val canonicalDest = destDir.canonicalPath
            var count = 0
            ZipInputStream(FileInputStream(src).buffered()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val outFile = File(destDir, entry.name)
                    if (!outFile.canonicalPath.startsWith(canonicalDest + File.separator) &&
                        outFile.canonicalPath != canonicalDest
                    ) {
                        throw SecurityException("Entry ZIP di luar folder tujuan: ${entry.name}")
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            zis.copyTo(fos)
                        }
                        count++
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            "Berhasil mengekstrak $count file dari '$zipPath' ke '$finalDest'."
        } catch (t: Throwable) {
            "Error: Gagal mengekstrak '$zipPath': ${t.message ?: shellResult}"
        }
    }

    private fun executeLoadSkill(rawArgs: String): String {
        val skillName = rawArgs.lineSequence()
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.removeSurrounding("`")
            ?.removeSurrounding("\"")
            .orEmpty()

        if (skillName.isEmpty()) {
            return "Error: Nama skill kosong. Skills tersedia: ${AgentSkillRepository.formatSkillsSummary()}"
        }

        val content = AgentSkillRepository.loadSkill(skillName)
        return content ?: "Error: Skill '$skillName' tidak ditemukan di ${AgentSkillRepository.SKILLS_DIR_PATH}. Skills tersedia: ${AgentSkillRepository.formatSkillsSummary()}"
    }

    private fun executeListSkills(): String {
        val skills = AgentSkillRepository.listSkills()
        return if (skills.isEmpty()) {
            "Daftar skills kosong (belum ada file .md di ${AgentSkillRepository.SKILLS_DIR_PATH})."
        } else {
            "Skills tersedia (${skills.size}):\n" + skills.joinToString("\n") { "- $it" }
        }
    }

    private fun executeRunNode(rawArgs: String): String {
        val scriptPath = rawArgs.lineSequence()
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.removeSurrounding("`")
            ?.removeSurrounding("\"")
            ?.trim()
            .orEmpty()

        if (scriptPath.isEmpty()) {
            return "Error: Path file JavaScript untuk run_node kosong."
        }
        return RootShellExecutor.runNodeScript(scriptPath)
    }

    private fun executeCurlDownload(rawArgs: String): String {
        val cleaned = rawArgs.replace("\r\n", "\n").trim()
        if (cleaned.isEmpty()) {
            return "Error: Argumen curl_download kosong. Gunakan format: <url> <dest>"
        }

        val url: String
        val dest: String
        when {
            cleaned.contains("\n---\n") -> {
                val parts = cleaned.split("\n---\n", limit = 2)
                url = parts[0].trim().removeSurrounding("`").removeSurrounding("\"")
                dest = parts[1].trim().removeSurrounding("`").removeSurrounding("\"")
            }
            cleaned.lines().count { it.isNotBlank() } >= 2 -> {
                val lines = cleaned.lines().map { it.trim().removeSurrounding("`").removeSurrounding("\"") }.filter { it.isNotEmpty() }
                url = lines[0]
                dest = lines[1]
            }
            else -> {
                val tokens = cleaned.split(Regex("""\s+"""), limit = 2)
                url = tokens.getOrElse(0) { "" }.removeSurrounding("`").removeSurrounding("\"")
                dest = tokens.getOrElse(1) { "" }.trim().removeSurrounding("`").removeSurrounding("\"")
            }
        }

        if (url.isBlank() || dest.isBlank()) {
            return "Error: Format curl_download harus '<url> <dest>'."
        }
        return RootShellExecutor.downloadWithCurl(url, dest)
    }

    private fun executeInstallPkg(rawArgs: String): String {
        val pkgName = rawArgs.lineSequence()
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.removeSurrounding("`")
            ?.removeSurrounding("\"")
            ?.trim()
            .orEmpty()

        if (pkgName.isEmpty()) {
            return "Error: Nama paket Termux untuk install_pkg kosong."
        }
        return RootShellExecutor.installTermuxPackage(pkgName)
    }

    private fun executeSendIntent(rawArgs: String): String {
        val cleaned = rawArgs.replace("\r\n", "\n").trim()
        if (cleaned.isEmpty()) {
            return "Error: Argumen send_intent kosong. Gunakan format: <action> <data>"
        }

        val action: String
        val data: String?
        when {
            cleaned.contains("\n---\n") -> {
                val parts = cleaned.split("\n---\n", limit = 2)
                action = parts[0].trim().removeSurrounding("`").removeSurrounding("\"")
                data = parts[1].trim().removeSurrounding("`").removeSurrounding("\"").ifBlank { null }
            }
            cleaned.lines().count { it.isNotBlank() } >= 2 -> {
                val lines = cleaned.lines().map { it.trim().removeSurrounding("`").removeSurrounding("\"") }.filter { it.isNotEmpty() }
                action = lines[0]
                data = lines.getOrNull(1)?.ifBlank { null }
            }
            else -> {
                val tokens = cleaned.split(Regex("""\s+"""), limit = 2)
                action = tokens.getOrElse(0) { "" }.removeSurrounding("`").removeSurrounding("\"")
                data = tokens.getOrNull(1)?.trim()?.removeSurrounding("`")?.removeSurrounding("\"")?.ifBlank { null }
            }
        }

        if (action.isBlank()) {
            return "Error: Action Android Intent kosong."
        }
        return RootShellExecutor.sendAndroidIntent(action, data)
    }

    private fun executeScreenshot(rawArgs: String): String {
        val path = rawArgs.lineSequence()
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.removeSurrounding("`")
            ?.removeSurrounding("\"")
            ?.trim()
            .orEmpty()
            .ifBlank { "/sdcard/xelosgano_screenshot.png" }

        return RootShellExecutor.captureScreenshot(path)
    }

    private fun executeNotify(rawArgs: String, context: Context): String {
        val cleaned = rawArgs.replace("\r\n", "\n").trim()
        if (cleaned.isEmpty()) {
            return "Error: Argumen notify kosong. Gunakan format: <title>\\n<message>"
        }

        val title: String
        val message: String
        when {
            cleaned.contains("\n---\n") -> {
                val parts = cleaned.split("\n---\n", limit = 2)
                title = parts[0].trim().ifBlank { "Xelosgano AI" }
                message = parts[1].trim()
            }
            else -> {
                val lines = cleaned.lines()
                if (lines.size >= 2) {
                    title = lines[0].trim().ifBlank { "Xelosgano AI" }
                    message = lines.drop(1).joinToString("\n").trim()
                } else {
                    title = "Xelosgano AI"
                    message = cleaned
                }
            }
        }

        if (message.isBlank()) {
            return "Error: Pesan notifikasi kosong. Gunakan format: <title>\\n<message>"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                return "Error: Izin POST_NOTIFICATIONS belum diberikan oleh pengguna."
            }
        }

        return try {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return "Error: NotificationManager tidak tersedia."

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    AGENT_NOTIFICATION_CHANNEL_ID,
                    AGENT_NOTIFICATION_CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_DEFAULT
                )
                notificationManager.createNotificationChannel(channel)
            }

            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Notification.Builder(context, AGENT_NOTIFICATION_CHANNEL_ID)
            } else {
                @Suppress("DEPRECATION")
                Notification.Builder(context)
            }

            val notification = builder
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(Notification.BigTextStyle().bigText(message))
                .setAutoCancel(true)
                .build()

            val notificationId = (System.currentTimeMillis() and 0x7FFFFFFFL).toInt()
            notificationManager.notify(notificationId, notification)
            "Notifikasi berhasil dikirim (ID=$notificationId, Title='$title')."
        } catch (t: Throwable) {
            "Error: Gagal mengirim notifikasi: ${t.message}"
        }
    }

    private suspend fun executeClipboardGet(context: Context): String {
        return withContext(Dispatchers.Main) {
            try {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    ?: return@withContext "Error: ClipboardManager tidak tersedia."
                val clip = clipboard.primaryClip
                if (clip == null || clip.itemCount == 0) {
                    return@withContext "(Clipboard kosong)"
                }
                val text = clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
                if (text.isEmpty()) "(Clipboard kosong)" else text
            } catch (t: Throwable) {
                "Error: Gagal membaca clipboard: ${t.message}"
            }
        }
    }

    private suspend fun executeClipboardSet(rawArgs: String, context: Context): String {
        val text = stripOptionalCodeFence(rawArgs)
        if (text.isEmpty()) {
            return "Error: Teks untuk clipboard_set kosong."
        }
        return withContext(Dispatchers.Main) {
            try {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    ?: return@withContext "Error: ClipboardManager tidak tersedia."
                val clip = ClipData.newPlainText("Xelosgano AI", text)
                clipboard.setPrimaryClip(clip)
                "Teks berhasil disalin ke clipboard (${text.length} karakter)."
            } catch (t: Throwable) {
                "Error: Gagal menulis ke clipboard: ${t.message}"
            }
        }
    }

    private fun executeTap(rawArgs: String): String {
        val nums = Regex("""-?\d+""").findAll(rawArgs).mapNotNull { it.value.toIntOrNull() }.toList()
        if (nums.size < 2) {
            return "Error: Format tap tidak valid. Gunakan '<x>,<y>' (contoh: 540,1200)."
        }
        return RootShellExecutor.inputTap(nums[0], nums[1])
    }

    private fun executeSwipe(rawArgs: String): String {
        val nums = Regex("""-?\d+""").findAll(rawArgs).mapNotNull { it.value.toIntOrNull() }.toList()
        if (nums.size < 4) {
            return "Error: Format swipe tidak valid. Gunakan '<x1>,<y1>,<x2>,<y2>' (contoh: 500,1500,500,500)."
        }
        return RootShellExecutor.inputSwipe(nums[0], nums[1], nums[2], nums[3])
    }

    private fun executeZipFiles(rawArgs: String): String {
        val cleaned = rawArgs.replace("\r\n", "\n").trim()
        if (cleaned.isEmpty()) {
            return "Error: Argumen zip_files kosong. Gunakan format: <zip_path>\\n<file1>\\n<file2>..."
        }

        val normalizedLines = if (cleaned.contains("\n---\n")) {
            val parts = cleaned.split("\n---\n", limit = 2)
            listOf(parts[0].trim()) + parts[1].lines()
        } else {
            cleaned.lines()
        }

        val tokens = normalizedLines
            .map { it.trim().removeSurrounding("`").removeSurrounding("\"").trim() }
            .filter { it.isNotEmpty() }

        if (tokens.size < 2) {
            return "Error: Format zip_files harus '<zip_path>\\n<file1>\\n<file2>...' (minimal 1 file sumber)."
        }

        val zipPath = tokens[0]
        val sourcePaths = tokens.drop(1)
        val zipFile = File(zipPath)

        return try {
            zipFile.parentFile?.let { parent ->
                if (!parent.exists()) parent.mkdirs()
            }

            val missingSources = mutableListOf<String>()
            var entriesWritten = 0
            val usedEntryNames = mutableSetOf<String>()

            ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
                for (srcPath in sourcePaths) {
                    val srcFile = File(srcPath)
                    if (!srcFile.exists() || !srcFile.canRead()) {
                        missingSources.add(srcPath)
                        continue
                    }
                    if (srcFile.isDirectory) {
                        val baseParent = srcFile.parentFile
                        srcFile.walkTopDown().filter { it.isFile && it.canRead() }.forEach { child ->
                            val relPath = if (baseParent != null) {
                                child.relativeTo(baseParent).path.replace(File.separatorChar, '/')
                            } else {
                                "${srcFile.name}/${child.relativeTo(srcFile).path.replace(File.separatorChar, '/')}"
                            }
                            if (usedEntryNames.add(relPath)) {
                                addFileToZipStream(zos, child, relPath)
                                entriesWritten++
                            }
                        }
                    } else {
                        var entryName = srcFile.name
                        if (!usedEntryNames.add(entryName)) {
                            entryName = "${entriesWritten}_${srcFile.name}"
                            usedEntryNames.add(entryName)
                        }
                        addFileToZipStream(zos, srcFile, entryName)
                        entriesWritten++
                    }
                }
            }

            if (entriesWritten == 0) {
                zipFile.delete()
                return "Error: Tidak ada file sumber yang berhasil dikompres ke '$zipPath'. Tidak ditemukan: ${missingSources.joinToString(", ")}"
            }

            if (!zipFile.exists() || zipFile.length() == 0L) {
                return "Error: Verifikasi gagal — file ZIP '$zipPath' tidak terbentuk atau kosong."
            }

            val verifiedEntries = ZipFile(zipFile).use { zf ->
                zf.entries().asSequence().map { it.name }.toList()
            }
            if (verifiedEntries.isEmpty()) {
                return "Error: Verifikasi gagal — file ZIP '$zipPath' tidak memiliki entri."
            }

            val missingNote = if (missingSources.isNotEmpty()) {
                "\nPeringatan: sumber tidak ditemukan/tidak dapat dibaca: ${missingSources.joinToString(", ")}"
            } else {
                ""
            }
            "Berhasil membuat ZIP '$zipPath' (${zipFile.length()} bytes, ${verifiedEntries.size} entri terverifikasi: ${verifiedEntries.take(10).joinToString(", ")}).$missingNote"
        } catch (t: Throwable) {
            "Error: Gagal membuat ZIP '$zipPath': ${t.message}"
        }
    }

    private fun addFileToZipStream(zos: ZipOutputStream, file: File, entryName: String) {
        val entry = ZipEntry(entryName).apply {
            time = file.lastModified()
        }
        zos.putNextEntry(entry)
        BufferedInputStream(FileInputStream(file)).use { bis ->
            bis.copyTo(zos)
        }
        zos.closeEntry()
    }

    private fun executeUnzipFile(rawArgs: String): String {
        val cleaned = rawArgs.replace("\r\n", "\n").trim()
        if (cleaned.isEmpty()) {
            return "Error: Argumen unzip_file kosong. Gunakan format: <zip_path> <dest_folder>"
        }

        val zipPath: String
        val destFolder: String
        when {
            cleaned.contains("\n---\n") -> {
                val parts = cleaned.split("\n---\n", limit = 2)
                zipPath = parts[0].trim().removeSurrounding("`").removeSurrounding("\"")
                destFolder = parts[1].trim().removeSurrounding("`").removeSurrounding("\"")
            }
            cleaned.lines().count { it.isNotBlank() } >= 2 -> {
                val lines = cleaned.lines().map { it.trim().removeSurrounding("`").removeSurrounding("\"") }.filter { it.isNotEmpty() }
                zipPath = lines[0]
                destFolder = lines[1]
            }
            else -> {
                val tokens = cleaned.split(Regex("""\s+"""), limit = 2)
                zipPath = tokens.getOrElse(0) { "" }.removeSurrounding("`").removeSurrounding("\"")
                destFolder = tokens.getOrElse(1) { "" }.trim().removeSurrounding("`").removeSurrounding("\"")
            }
        }

        if (zipPath.isBlank() || destFolder.isBlank()) {
            return "Error: Format unzip_file harus '<zip_path> <dest_folder>'."
        }

        val srcZip = File(zipPath)
        if (!srcZip.exists() || !srcZip.isFile || !srcZip.canRead()) {
            return "Error: File ZIP '$zipPath' tidak ditemukan atau tidak dapat dibaca."
        }

        val destDir = File(destFolder)
        return try {
            if (!destDir.exists() && !destDir.mkdirs()) {
                return "Error: Gagal membuat folder tujuan '$destFolder'."
            }
            val canonicalDest = destDir.canonicalPath
            val extractedFiles = mutableListOf<File>()

            ZipInputStream(BufferedInputStream(FileInputStream(srcZip))).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val outFile = File(destDir, entry.name)
                    if (!outFile.canonicalPath.startsWith(canonicalDest + File.separator) &&
                        outFile.canonicalPath != canonicalDest
                    ) {
                        throw SecurityException("Entry ZIP di luar folder tujuan: ${entry.name}")
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        BufferedOutputStream(FileOutputStream(outFile)).use { bos ->
                            zis.copyTo(bos)
                        }
                        extractedFiles.add(outFile)
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val verifiedCount = extractedFiles.count { it.exists() && it.isFile }
            if (verifiedCount == 0) {
                return "Error: Verifikasi ekstrak ZIP gagal — tidak ada file yang diekstrak ke '$destFolder'."
            }

            val preview = extractedFiles.take(10).joinToString(", ") { it.name }
            "Berhasil mengekstrak $verifiedCount file dari '$zipPath' ke '$destFolder' (terverifikasi: $preview)."
        } catch (t: Throwable) {
            "Error: Gagal mengekstrak '$zipPath' ke '$destFolder': ${t.message}"
        }
    }

    private fun cleanSinglePathArg(rawArgs: String): String {
        return rawArgs.lineSequence()
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.removeSurrounding("`")
            ?.removeSurrounding("\"")
            ?.trim()
            .orEmpty()
    }

    private fun parseTwoPathArgs(rawArgs: String): Pair<String, String> {
        val cleaned = rawArgs.replace("\r\n", "\n").trim()
        if (cleaned.isEmpty()) return "" to ""
        return when {
            cleaned.contains("\n---\n") -> {
                val parts = cleaned.split("\n---\n", limit = 2)
                parts[0].trim().removeSurrounding("`").removeSurrounding("\"") to
                    parts[1].trim().removeSurrounding("`").removeSurrounding("\"")
            }
            cleaned.lines().count { it.isNotBlank() } >= 2 -> {
                val lines = cleaned.lines()
                    .map { it.trim().removeSurrounding("`").removeSurrounding("\"") }
                    .filter { it.isNotEmpty() }
                lines[0] to lines[1]
            }
            else -> {
                val tokens = cleaned.split(Regex("""\s+"""), limit = 2)
                tokens.getOrElse(0) { "" }.removeSurrounding("`").removeSurrounding("\"") to
                    tokens.getOrElse(1) { "" }.trim().removeSurrounding("`").removeSurrounding("\"")
            }
        }
    }

    private fun executeMkdir(rawArgs: String): String {
        val path = cleanSinglePathArg(rawArgs)
        return RootShellExecutor.makeDirectory(path)
    }

    private fun executeDeleteFile(rawArgs: String): String {
        val path = cleanSinglePathArg(rawArgs)
        return RootShellExecutor.deletePath(path)
    }

    private fun executeMoveFile(rawArgs: String): String {
        val (src, dest) = parseTwoPathArgs(rawArgs)
        if (src.isBlank() || dest.isBlank()) {
            return "Error: Format move_file harus '<src>\\n<dest>'."
        }
        return RootShellExecutor.movePath(src, dest)
    }

    private fun executeCopyFile(rawArgs: String): String {
        val (src, dest) = parseTwoPathArgs(rawArgs)
        if (src.isBlank() || dest.isBlank()) {
            return "Error: Format copy_file harus '<src>\\n<dest>'."
        }
        return RootShellExecutor.copyPath(src, dest)
    }

    private fun executeGetFileInfo(rawArgs: String): String {
        val path = cleanSinglePathArg(rawArgs)
        return RootShellExecutor.getFileInfo(path)
    }

    private fun executeFindFiles(rawArgs: String): String {
        val (dir, pattern) = parseTwoPathArgs(rawArgs)
        if (pattern.isBlank()) {
            return if (dir.isNotBlank()) {
                RootShellExecutor.findFiles("/sdcard", dir)
            } else {
                "Error: Format find_files harus '<dir>\\n<pattern>'."
            }
        }
        return RootShellExecutor.findFiles(dir, pattern)
    }

    private fun executeReadLines(rawArgs: String): String {
        val cleaned = rawArgs.replace("\r\n", "\n").trim()
        if (cleaned.isEmpty()) {
            return "Error: Argumen read_lines kosong. Gunakan format: <path>\\n<start>\\n<end>"
        }

        val tokens = if (cleaned.contains("\n---\n")) {
            cleaned.split("\n---\n").flatMap { it.lines() }
        } else {
            cleaned.lines()
        }
            .map { it.trim().removeSurrounding("`").removeSurrounding("\"") }
            .filter { it.isNotEmpty() }

        val path = tokens.getOrElse(0) { "" }
        val start = tokens.getOrNull(1)?.toIntOrNull()
        val end = tokens.getOrNull(2)?.toIntOrNull() ?: start

        if (path.isBlank() || start == null || end == null || start < 1 || end < start) {
            return "Error: Format read_lines harus '<path>\\n<start>\\n<end>' dengan start >= 1 dan end >= start."
        }

        val content = executeReadFile(path)
        if (content.startsWith("Error:", ignoreCase = true)) {
            return content
        }

        val lines = if (content.isEmpty()) emptyList() else content.replace("\r\n", "\n").lines()
        if (lines.isEmpty()) {
            return "(File '$path' kosong)"
        }
        if (start > lines.size) {
            return "Error: Baris awal ($start) melebihi total baris file '$path' (${lines.size} baris)."
        }

        val fromIdx = start - 1
        val toIdx = minOf(end, lines.size) - 1
        val builder = StringBuilder("Isi '$path' baris $start..${toIdx + 1} (dari ${lines.size} baris):\n")
        for (i in fromIdx..toIdx) {
            builder.append(i + 1).append(": ").append(lines[i])
            if (i < toIdx) builder.append('\n')
        }
        return builder.toString()
    }

    private fun executeAppendFile(rawArgs: String): String {
        val normalized = rawArgs.replace("\r\n", "\n")
        if (normalized.isBlank()) {
            return "Error: Argumen append_file kosong. Gunakan format: <path>\\n<content>"
        }

        val path: String
        val rawContent: String
        val sepMatch = Regex("""\n---\n""").find(normalized)
        if (sepMatch != null) {
            path = cleanSinglePathArg(normalized.substring(0, sepMatch.range.first))
            rawContent = normalized.substring(sepMatch.range.last + 1)
        } else {
            val firstNewline = normalized.indexOf('\n')
            if (firstNewline == -1) {
                return "Error: Format append_file harus '<path>\\n<content>'."
            }
            path = cleanSinglePathArg(normalized.substring(0, firstNewline))
            rawContent = normalized.substring(firstNewline + 1)
        }

        if (path.isBlank()) {
            return "Error: Path file untuk append_file kosong."
        }
        val content = stripOptionalCodeFence(rawContent)
        if (content.isEmpty()) {
            return "Error: Konten untuk append_file kosong."
        }
        return RootShellExecutor.appendToFile(path, content)
    }

    private fun executeTruncateFile(rawArgs: String): String {
        val path = cleanSinglePathArg(rawArgs)
        return RootShellExecutor.truncateFile(path)
    }

    private fun executeHttpPost(rawArgs: String): String {
        val normalized = rawArgs.replace("\r\n", "\n").trim()
        if (normalized.isEmpty()) {
            return "Error: Argumen http_post kosong. Gunakan format: <url>\\n<body>"
        }

        val urlStr: String
        val body: String
        val sepMatch = Regex("""\n---\n""").find(normalized)
        if (sepMatch != null) {
            urlStr = cleanSinglePathArg(normalized.substring(0, sepMatch.range.first))
            body = stripOptionalCodeFence(normalized.substring(sepMatch.range.last + 1).trim())
        } else {
            val firstNewline = normalized.indexOf('\n')
            if (firstNewline == -1) {
                urlStr = cleanSinglePathArg(normalized)
                body = ""
            } else {
                urlStr = cleanSinglePathArg(normalized.substring(0, firstNewline))
                body = stripOptionalCodeFence(normalized.substring(firstNewline + 1).trim())
            }
        }

        if (urlStr.isEmpty() || (!urlStr.startsWith("http://", ignoreCase = true) && !urlStr.startsWith("https://", ignoreCase = true))) {
            return "Error: URL tidak valid ('$urlStr'). Harus diawali http:// atau https://."
        }

        var connection: HttpURLConnection? = null
        return try {
            val url = URL(urlStr)
            val contentType = if (body.trimStart().startsWith("{") || body.trimStart().startsWith("[")) {
                "application/json; charset=utf-8"
            } else {
                "text/plain; charset=utf-8"
            }
            val payloadBytes = body.toByteArray(Charsets.UTF_8)

            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15000
                readTimeout = 15000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android 13; Mobile)")
                setRequestProperty("Content-Type", contentType)
                setRequestProperty("Accept", "application/json,text/plain,*/*")
            }

            connection.outputStream.use { os ->
                os.write(payloadBytes)
                os.flush()
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else (connection.errorStream ?: connection.inputStream)
            val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                return "Error: HTTP $code saat POST ke '$urlStr': ${responseText.take(1000)}"
            }
            if (responseText.length > 6000) {
                "HTTP $code:\n" + responseText.take(6000) + "\n... [respons dipotong, total ${responseText.length} karakter]"
            } else {
                "HTTP $code:\n$responseText"
            }
        } catch (t: Throwable) {
            "Error: Gagal melakukan http_post ke '$urlStr': ${t.message}"
        } finally {
            try {
                connection?.disconnect()
            } catch (_: Throwable) {
            }
        }
    }

    private fun executeGetEnv(rawArgs: String): String {
        val varName = cleanSinglePathArg(rawArgs)
        return RootShellExecutor.getEnvVar(varName)
    }

    private fun executeKillProcess(rawArgs: String): String {
        val pid = rawArgs.trim().toIntOrNull()
            ?: Regex("""\d+""").find(rawArgs)?.value?.toIntOrNull()
        if (pid == null || pid <= 0) {
            return "Error: PID untuk kill_process tidak valid ('$rawArgs'). Gunakan angka PID > 0."
        }
        return RootShellExecutor.killProcess(pid)
    }

    private fun executeVibrate(rawArgs: String, context: Context): String {
        val parsedMs = rawArgs.trim().toLongOrNull()
            ?: Regex("""\d+""").find(rawArgs)?.value?.toLongOrNull()
        if (parsedMs == null || parsedMs <= 0L) {
            return "Error: Durasi vibrate tidak valid ('$rawArgs'). Gunakan angka milidetik > 0 (contoh: 300)."
        }
        val durationMs = parsedMs.coerceIn(1L, 10_000L)

        return try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }

            if (vibrator == null || !vibrator.hasVibrator()) {
                return "Error: Vibrator tidak tersedia pada perangkat ini."
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(durationMs)
            }
            "Perangkat berhasil digetarkan selama ${durationMs}ms."
        } catch (t: Throwable) {
            "Error: Gagal menggetarkan perangkat: ${t.message}"
        }
    }

    private suspend fun executeToast(rawArgs: String, context: Context): String {
        val message = stripOptionalCodeFence(rawArgs).trim()
        if (message.isEmpty()) {
            return "Error: Pesan untuk toast kosong."
        }
        return withContext(Dispatchers.Main) {
            try {
                Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
                "Toast ditampilkan: '$message'"
            } catch (t: Throwable) {
                "Error: Gagal menampilkan Toast: ${t.message}"
            }
        }
    }

    private fun executeOpenApp(rawArgs: String): String {
        val pkg = cleanSinglePathArg(rawArgs)
        return RootShellExecutor.openApp(pkg)
    }

    private fun executeRemember(rawArgs: String, context: Context): String {
        val normalized = rawArgs.replace("\r\n", "\n")
        val sepIndex = normalized.indexOf("\n---\n")
        val (keyRaw, valueRaw) = if (sepIndex >= 0) {
            normalized.substring(0, sepIndex) to normalized.substring(sepIndex + "\n---\n".length)
        } else {
            val lines = normalized.lines().filter { it.isNotBlank() }
            if (lines.size >= 2) {
                lines.first() to lines.drop(1).joinToString("\n")
            } else {
                "" to ""
            }
        }

        val key = keyRaw.trim().removeSurrounding("`").removeSurrounding("\"").trim()
        val value = stripOptionalCodeFence(valueRaw).trim()
        if (key.isEmpty() || value.isEmpty()) {
            return "Error: Format args remember harus <key>\\n---\\n<value>."
        }

        val entry = AgentMemoryRepository.remember(
            context = context,
            type = "fact",
            key = key,
            value = value,
            importance = 0.7f
        )
        return "Disimpan: ${entry.key} = ${entry.value}"
    }

    private fun executeRecall(rawArgs: String, context: Context): String {
        val query = rawArgs.trim().removeSurrounding("`").removeSurrounding("\"").trim()
        if (query.isEmpty()) {
            val all = AgentMemoryRepository.getAll(context).take(10)
            if (all.isEmpty()) return "Memori jangka panjang masih kosong."
            return buildString {
                append("Daftar memori terbaru (${all.size} entri):\n")
                all.forEach { entry ->
                    append("- [${entry.key}] (${entry.type}, imp=${entry.importance}): ${entry.value}\n")
                }
            }.trimEnd()
        }

        val exact = AgentMemoryRepository.recall(context, query)
        val matches = AgentMemoryRepository.search(context, query, limit = 10)
        val combined = buildList {
            if (exact != null) add(exact)
            matches.forEach { m ->
                if (none { it.key.equals(m.key, ignoreCase = true) }) {
                    add(m)
                }
            }
        }
        if (combined.isEmpty()) {
            return "Tidak ada memori untuk '$query'"
        }
        return buildString {
            append("Hasil pencarian memori untuk '$query' (${combined.size} entri):\n")
            combined.forEach { entry ->
                append("- [${entry.key}] (${entry.type}, imp=${entry.importance}): ${entry.value}\n")
            }
        }.trimEnd()
    }

    private fun executeMakeFolderTool(rawArgs: String): String {
        val path = extractSinglePathArg(rawArgs)
        if (path.isEmpty()) {
            return "Error: Argumen make_folder kosong. Gunakan format: <path>"
        }
        val ok = ZipFolderHelper.createFolder(path)
        return if (ok) {
            "Sukses: Folder berhasil dibuat di '$path' (tanpa root)."
        } else {
            "Error: Gagal membuat folder di '$path'. Pastikan path valid dan dapat ditulis."
        }
    }

    private fun executeZipCreateTool(rawArgs: String): String {
        val pair = extractTwoPathArgs(rawArgs)
            ?: return "Error: Format zip_create harus '<source_path>\\n<zip_path>'."
        val (sourcePath, zipPath) = pair
        val sourceFile = File(sourcePath)
        if (!sourceFile.exists()) {
            return "Error: Source path '$sourcePath' tidak ditemukan."
        }
        val ok = ZipFolderHelper.createZip(sourcePath, zipPath)
        if (!ok) {
            return "Error: Gagal membuat ZIP dari '$sourcePath' ke '$zipPath'."
        }
        val outFile = File(zipPath)
        val sizeText = if (outFile.exists()) " (${ZipFolderHelper.formatSize(outFile.length())})" else ""
        return "Sukses: ZIP berhasil dibuat di '$zipPath'$sizeText dari '$sourcePath' (tanpa root)."
    }

    private fun executeZipExtractTool(rawArgs: String): String {
        val pair = extractTwoPathArgs(rawArgs)
            ?: return "Error: Format zip_extract harus '<zip_path>\\n<dest_folder>'."
        val (zipPath, destFolder) = pair
        val srcFile = File(zipPath)
        if (!srcFile.exists() || !srcFile.isFile) {
            return "Error: File ZIP '$zipPath' tidak ditemukan."
        }
        val ok = ZipFolderHelper.extractZip(zipPath, destFolder)
        return if (ok) {
            "Sukses: Arsip '$zipPath' berhasil diekstrak ke '$destFolder' (tanpa root)."
        } else {
            "Error: Gagal mengekstrak '$zipPath' ke '$destFolder'. Pastikan file ZIP valid dan path dapat ditulis."
        }
    }

    private fun executeListZipTool(rawArgs: String): String {
        val zipPath = extractSinglePathArg(rawArgs)
        if (zipPath.isEmpty()) {
            return "Error: Argumen list_zip kosong. Gunakan format: <zip_path>"
        }
        val srcFile = File(zipPath)
        if (!srcFile.exists() || !srcFile.isFile) {
            return "Error: File ZIP '$zipPath' tidak ditemukan."
        }
        val entries = ZipFolderHelper.listZipContents(zipPath)
        if (entries.isEmpty()) {
            return "ZIP '$zipPath' kosong atau tidak dapat dibaca."
        }
        return buildString {
            append("Isi ZIP '$zipPath' (${entries.size} item):\n")
            entries.forEach { append("- ").append(it).append('\n') }
        }.trimEnd()
    }

    private fun executeDeletePathTool(rawArgs: String): String {
        val path = extractSinglePathArg(rawArgs)
        if (path.isEmpty()) {
            return "Error: Argumen delete_path kosong. Gunakan format: <path>"
        }
        val target = File(path)
        if (!target.exists()) {
            return "Error: Path '$path' tidak ditemukan."
        }
        val wasDir = target.isDirectory
        val ok = ZipFolderHelper.deletePath(path)
        return if (ok) {
            "Sukses: ${if (wasDir) "Folder" else "File"} '$path' berhasil dihapus."
        } else {
            "Error: Gagal menghapus '$path'. Pastikan izin akses tersedia."
        }
    }

    private fun extractSinglePathArg(rawArgs: String): String {
        return rawArgs.lineSequence()
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.removeSurrounding("`")
            ?.removeSurrounding("\"")
            ?.removeSurrounding("'")
            ?.trim()
            .orEmpty()
    }

    private fun extractTwoPathArgs(rawArgs: String): Pair<String, String>? {
        val cleaned = rawArgs.replace("\r\n", "\n").trim()
        if (cleaned.isEmpty()) return null
        val parts = if (cleaned.contains("\n---\n")) {
            cleaned.split("\n---\n", limit = 2)
        } else {
            cleaned.lines().filter { it.isNotBlank() }
        }
        if (parts.size < 2) return null
        val first = parts[0].trim().removeSurrounding("`").removeSurrounding("\"").removeSurrounding("'").trim()
        val second = parts[1].trim().removeSurrounding("`").removeSurrounding("\"").removeSurrounding("'").trim()
        if (first.isEmpty() || second.isEmpty()) return null
        return first to second
    }

    private fun stripOptionalCodeFence(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return raw
        val lines = trimmed.lines()
        return if (lines.size >= 2 && lines.first().trimStart().startsWith("```") && lines.last().trim() == "```") {
            lines.subList(1, lines.size - 1).joinToString("\n")
        } else {
            raw
        }
    }

    private fun parseToolKeyValues(rawArgs: String): Map<String, String> {
        val out = mutableMapOf<String, String>()
        val trimmed = rawArgs.trim()
        if (trimmed.isEmpty()) return out
        if (trimmed.startsWith("{")) {
            val obj = runCatching { JSONObject(trimmed) }.getOrNull()
            if (obj != null) {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    out[k.trim().lowercase()] = obj.optString(k, "").trim()
                }
                return out
            }
        }
        trimmed.split(',', '\n', ';').forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0) {
                val k = part.substring(0, idx).trim().lowercase()
                val v = part.substring(idx + 1).trim().removeSurrounding("\"").removeSurrounding("'")
                if (k.isNotEmpty() && v.isNotEmpty()) out[k] = v
            }
        }
        return out
    }

    private fun executeOtakTiruTrain(rawArgs: String, context: Context): String {
        val params = parseToolKeyValues(rawArgs)
        val folder = params["folder"]?.ifBlank { null } ?: OtakTiruDataset.DEFAULT_DATASET_DIR
        val ukuran = if (params["ukuran"]?.lowercase() == "besar") "besar" else "kecil"
        val epochs = params["epochs"]?.toIntOrNull()?.coerceIn(10, 50000) ?: 1000
        val batchSize = params["batch"]?.toIntOrNull()?.coerceIn(1, 64) ?: 16
        val lr = params["lr"]?.toFloatOrNull()?.coerceIn(1e-6f, 0.1f) ?: 3e-4f

        val ds = OtakTiruDataset.bacaFolder(folder)
        OtakTiruStateHolder.cachedDataset = ds
        if (ds.data.isEmpty()) {
            return "Error: Tidak ada data rekaman .jsonl valid di '$folder'."
        }
        val outFile = OtakTiruTrainer.resolveWritableModelFile(context)
        val result = OtakTiruTrainer.latih(
            data = ds.data,
            ukuran = ukuran,
            epochs = epochs,
            batchSize = batchSize,
            lr = lr,
            outputPath = outFile.absolutePath,
            context = context,
            segments = ds.segments
        )
        return String.format(
            java.util.Locale.US,
            "Sukses: Otak Tiru dilatih (%s, %d putaran terbaik). Akurasi benar=%.1f%%, buta=%.1f%%, ulang=%.1f%%, banyak=%.1f%%. File: %s (%.2f MB)",
            ukuran,
            result.bestEpoch,
            result.metrics.benar,
            result.metrics.buta,
            result.metrics.ulang,
            result.metrics.banyak,
            result.modelPath,
            result.sizeBytes / (1024f * 1024f)
        )
    }

    private fun executeOtakTiruPredict(rawArgs: String): String {
        val params = parseToolKeyValues(rawArgs)
        val tujuan = params["tujuan"]?.lowercase()
        if (!tujuan.isNullOrBlank() && tujuan in OtakTiruFitur.TUJUAN) {
            Minecraft120Bot.setTujuanTiru(tujuan)
        }
        if (Minecraft120Bot.otakTiru?.isLoaded() != true) {
            val loaded = Minecraft120Bot.loadOtakTiru(OtakTiruTrainer.DEFAULT_MODEL_PATH)
            if (!loaded) {
                return "Error: Model Otak Tiru belum dimuat dan '${OtakTiruTrainer.DEFAULT_MODEL_PATH}' tidak ditemukan."
            }
        }
        val pred = Minecraft120Bot.testPrediksiTiru()
            ?: return "Error: Gagal menjalankan prediksi Otak Tiru."
        return "Prediksi Otak Tiru (tujuan=${Minecraft120Bot.getTujuanTiru()}): ${pred.ringkas()}"
    }
}
