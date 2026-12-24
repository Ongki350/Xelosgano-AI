package com.example.ai

import android.util.Log
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

object RootShellExecutor {
    private const val TAG = "RootShellExecutor"
    private const val TIMEOUT_SECONDS = 1200L
    @Volatile
    private var termuxInstalledCached: Boolean? = null
    @Volatile
    private var suBlockedByOs: Boolean = false
    @Volatile
    private var rootAvailableCached: Boolean? = null

    fun isRootAvailable(): Boolean {
        rootAvailableCached?.let { return it }
        return checkRoot()
    }

    fun checkRoot(): Boolean {
        if (suBlockedByOs) {
            rootAvailableCached = false
            return false
        }
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
            val exited = process.waitFor(2, TimeUnit.SECONDS)
            val hasRoot = if (exited && process.exitValue() == 0) {
                val output = process.inputStream.bufferedReader().use { it.readText() }
                output.contains("uid=0")
            } else {
                process.destroyForcibly()
                false
            }
            rootAvailableCached = hasRoot
            hasRoot
        } catch (e: IOException) {
            Log.w(TAG, "Root (su) tidak tersedia: ${e.message}")
            suBlockedByOs = true
            rootAvailableCached = false
            false
        } catch (e: Throwable) {
            Log.w(TAG, "checkRoot gagal via su: ${e.message}")
            rootAvailableCached = false
            false
        }
    }

    fun isTermuxInstalled(): Boolean {
        termuxInstalledCached?.let { return it }
        val bashFile = File("/data/data/com.termux/files/usr/bin/bash")
        if (bashFile.exists()) {
            termuxInstalledCached = true
            return true
        }
        if (suBlockedByOs || !isRootAvailable()) {
            termuxInstalledCached = false
            return false
        }
        val isInstalled = try {
            val process = Runtime.getRuntime().exec(arrayOf("su", "-c", "test -x /data/data/com.termux/files/usr/bin/bash && echo 1"))
            val completed = process.waitFor(1, TimeUnit.SECONDS)
            if (completed && process.exitValue() == 0) {
                val out = process.inputStream.bufferedReader().use { it.readText() }.trim()
                out == "1"
            } else {
                false
            }
        } catch (_: Throwable) {
            false
        }
        termuxInstalledCached = isInstalled
        return isInstalled
    }

    @JvmOverloads
    fun execute(command: String, timeoutOverride: Long = TIMEOUT_SECONDS): String {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return "Perintah kosong."
        if (suBlockedByOs) {
            return "Error: Akses root (su) tidak tersedia di perangkat ini."
        }

        var process: Process? = null
        return try {
            val execArgs = if (isTermuxInstalled()) {
                val termuxEnv = "export PREFIX=/data/data/com.termux/files/usr; export HOME=/data/data/com.termux/files/home; export PATH=/data/data/com.termux/files/usr/bin:\$PATH; export LD_LIBRARY_PATH=/data/data/com.termux/files/usr/lib; "
                val escapedCmd = trimmed.replace("\"", "\\\"")
                arrayOf("su", "-c", "/data/data/com.termux/files/usr/bin/bash -c \"$termuxEnv$escapedCmd\"")
            } else {
                arrayOf("su", "-c", trimmed)
            }

            process = Runtime.getRuntime().exec(execArgs)
            val completed = process.waitFor(timeoutOverride, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                return "Error: Timeout (melebihi $timeoutOverride detik)."
            }

            val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
            val error = process.errorStream.bufferedReader().use { it.readText() }.trim()
            val exitCode = process.exitValue()

            when {
                output.isNotBlank() && error.isNotBlank() -> "$output\n$error"
                output.isNotBlank() -> output
                error.isNotBlank() -> error
                exitCode == 0 -> "Perintah berhasil dieksekusi tanpa output."
                else -> "Perintah selesai dengan kode keluar: $exitCode."
            }
        } catch (e: IOException) {
            Log.w(TAG, "Perintah su tidak dapat dijalankan: ${e.message}")
            suBlockedByOs = true
            rootAvailableCached = false
            process?.destroyForcibly()
            "Error: Akses root (su) tidak tersedia di perangkat ini."
        } catch (t: Throwable) {
            Log.e(TAG, "Eksekusi shell error: ${t.message}", t)
            process?.destroyForcibly()
            "Error: ${t.message ?: "Gagal menjalankan perintah root."}"
        }
    }

    data class ShellExecResult(
        val output: String,
        val exitCode: Int
    )

    fun executeBatch(commands: List<String>): String {
        val result = executeBatchWithResult(commands)
        return if (result.exitCode != 0 && !result.output.startsWith("Error", ignoreCase = true)) {
            if (result.output.isBlank() || result.output == "Perintah berhasil dieksekusi tanpa output.") {
                "Error: Perintah gagal dengan exit code ${result.exitCode}."
            } else {
                "Error (exit code ${result.exitCode}):\n${result.output}"
            }
        } else {
            result.output
        }
    }

    fun executeBatchWithResult(commands: List<String>): ShellExecResult {
        val cleanedCommands = commands.map { it.trimEnd() }.filter { it.isNotBlank() }
        if (cleanedCommands.isEmpty()) {
            return ShellExecResult("Perintah kosong.", 0)
        }
        if (suBlockedByOs) {
            return ShellExecResult("Error: Akses root (su) tidak tersedia di perangkat ini.", 1)
        }

        val endMarker = "___END___"
        val exitMarkerPrefix = "___EXIT___:"
        var process: Process? = null
        return try {
            val pb = ProcessBuilder("su")
            pb.redirectErrorStream(true)
            process = pb.start()

            val activeProcess = process
            val outputBuilder = StringBuilder()
            val readerDone = java.util.concurrent.CountDownLatch(1)
            var readerError: Throwable? = null
            var capturedExitCode: Int? = null

            val readerThread = Thread {
                try {
                    activeProcess.inputStream.bufferedReader().use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            val trimmedLine = line.trim()
                            if (trimmedLine.startsWith(exitMarkerPrefix)) {
                                capturedExitCode = trimmedLine.removePrefix(exitMarkerPrefix).trim().toIntOrNull()
                                continue
                            }
                            if (trimmedLine == endMarker) {
                                break
                            }
                            if (line.contains(endMarker)) {
                                val beforeMarker = line.substringBefore(endMarker)
                                if (beforeMarker.isNotEmpty()) {
                                    if (outputBuilder.isNotEmpty()) outputBuilder.append('\n')
                                    outputBuilder.append(beforeMarker)
                                }
                                break
                            }
                            if (outputBuilder.isNotEmpty()) {
                                outputBuilder.append('\n')
                            }
                            outputBuilder.append(line)
                        }
                    }
                } catch (t: Throwable) {
                    readerError = t
                } finally {
                    readerDone.countDown()
                }
            }
            readerThread.isDaemon = true
            readerThread.start()

            val termuxReady = isTermuxInstalled()
            val bashCommand = if (termuxReady) {
                "/data/data/com.termux/files/usr/bin/bash"
            } else {
                "$(command -v bash >/dev/null 2>&1 && echo bash || echo sh)"
            }

            activeProcess.outputStream.bufferedWriter().use { writer ->
                if (termuxReady) {
                    writer.write(
                        "export PREFIX=/data/data/com.termux/files/usr; " +
                            "export HOME=/data/data/com.termux/files/home; " +
                            "export PATH=/data/data/com.termux/files/usr/bin:\$PATH; " +
                            "export LD_LIBRARY_PATH=/data/data/com.termux/files/usr/lib"
                    )
                    writer.write("\n")
                }
                for ((idx, cmd) in cleanedCommands.withIndex()) {
                    if (cmd.contains("\n")) {
                        val heredocMarker = if (cmd.lines().none { it.trim() == "EOF" }) {
                            "EOF"
                        } else {
                            "XELOSGANO_EOF_${System.nanoTime()}_$idx"
                        }
                        writer.write("cat << '$heredocMarker' | $bashCommand\n")
                        writer.write(cmd)
                        if (!cmd.endsWith("\n")) writer.write("\n")
                        writer.write("$heredocMarker\n")
                    } else {
                        writer.write(cmd)
                        writer.write("\n")
                    }
                }
                writer.write("__xelosgano_rc=$?\n")
                writer.write("echo \"${exitMarkerPrefix}\$__xelosgano_rc\"\n")
                writer.write("echo \"$endMarker\"\n")
                writer.flush()

                val completed = readerDone.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                if (!completed) {
                    activeProcess.destroyForcibly()
                    readerThread.interrupt()
                    return ShellExecResult("Error: Timeout (melebihi $TIMEOUT_SECONDS detik).", 124)
                }

                try {
                    writer.write("exit\n")
                    writer.flush()
                } catch (_: Throwable) {
                }
            }

            try {
                if (!activeProcess.waitFor(2, TimeUnit.SECONDS)) {
                    activeProcess.destroyForcibly()
                }
            } catch (_: Throwable) {
                activeProcess.destroyForcibly()
            }

            val processExitCode = try {
                activeProcess.exitValue()
            } catch (_: Throwable) {
                0
            }
            val effectiveExitCode = capturedExitCode ?: processExitCode
            val result = outputBuilder.toString().trim()
            val err = readerError
            when {
                result.isNotBlank() -> ShellExecResult(result, effectiveExitCode)
                err != null -> ShellExecResult(
                    "Error: ${err.message ?: "Gagal membaca output shell."}",
                    if (effectiveExitCode != 0) effectiveExitCode else 1
                )
                effectiveExitCode == 0 -> ShellExecResult("Perintah berhasil dieksekusi tanpa output.", 0)
                else -> ShellExecResult("Error: Perintah batch selesai dengan kode keluar: $effectiveExitCode.", effectiveExitCode)
            }
        } catch (e: IOException) {
            Log.w(TAG, "Perintah batch su tidak dapat dijalankan: ${e.message}")
            suBlockedByOs = true
            rootAvailableCached = false
            process?.destroyForcibly()
            ShellExecResult("Error: Akses root (su) tidak tersedia di perangkat ini.", 1)
        } catch (t: Throwable) {
            Log.e(TAG, "Eksekusi batch shell error: ${t.message}", t)
            process?.destroyForcibly()
            ShellExecResult("Error: ${t.message ?: "Gagal menjalankan perintah batch root."}", 1)
        } finally {
            try {
                process?.destroy()
            } catch (_: Throwable) {
            }
        }
    }

    @JvmOverloads
    fun executePythonCode(code: String, workingDir: String = "/sdcard"): String {
        val tempScriptPath = "/sdcard/xelosgano_tmp_script.py"
        if (code.isBlank()) return "Error: Kode Python kosong."
        val writeOut = writeFile(tempScriptPath, code)
        if (writeOut.startsWith("Error:", ignoreCase = true)) {
            return writeOut
        }
        return try {
            val cleanDir = workingDir.trim().ifEmpty { "/sdcard" }.replace("\"", "\\\"")
            val batchCmds = listOf(
                "mkdir -p \"$cleanDir\" && cd \"$cleanDir\"",
                "python3 $tempScriptPath"
            )
            executeBatch(batchCmds)
        } finally {
            try {
                execute("rm -f '$tempScriptPath'", 10L)
            } catch (_: Throwable) {
            }
        }
    }

    @JvmOverloads
    fun executeShellScript(script: String, workingDir: String = "/sdcard"): String {
        val tempScriptPath = "/sdcard/xelosgano_tmp_script.sh"
        if (script.isBlank()) return "Error: Skrip shell kosong."
        val writeOut = writeFile(tempScriptPath, script)
        if (writeOut.startsWith("Error:", ignoreCase = true)) {
            return writeOut
        }
        return try {
            val cleanDir = workingDir.trim().ifEmpty { "/sdcard" }.replace("\"", "\\\"")
            val shellCmd = if (isTermuxInstalled()) {
                "/data/data/com.termux/files/usr/bin/bash $tempScriptPath"
            } else {
                "if command -v bash >/dev/null 2>&1; then bash $tempScriptPath; else sh $tempScriptPath; fi"
            }
            val batchCmds = listOf(
                "mkdir -p \"$cleanDir\" && cd \"$cleanDir\"",
                shellCmd
            )
            executeBatch(batchCmds)
        } finally {
            try {
                execute("rm -f '$tempScriptPath'", 10L)
            } catch (_: Throwable) {
            }
        }
    }

    fun dumpScreen(): String {
        val dumpOut = execute("uiautomator dump /sdcard/window_dump.xml", 15L)
        val xmlContent = execute("cat /sdcard/window_dump.xml", 15L)
        return if (xmlContent.isNotBlank() && !xmlContent.startsWith("Error:")) {
            xmlContent
        } else {
            dumpOut
        }
    }

    fun extractZip(zipPath: String, destinationFolder: String): String {
        val cleanZip = zipPath.trim()
        val cleanDest = destinationFolder.trim()
        if (cleanZip.isEmpty()) return "Error: Path file ZIP kosong."
        if (cleanDest.isEmpty()) return "Error: Folder tujuan ekstrak kosong."

        val escapedZip = cleanZip.replace("\"", "\\\"")
        val escapedDest = cleanDest.replace("\"", "\\\"")
        val cmd = buildString {
            append("mkdir -p \"$escapedDest\" && ")
            append("if command -v unzip >/dev/null 2>&1; then ")
            append("unzip -o \"$escapedZip\" -d \"$escapedDest\"; ")
            append("elif command -v busybox >/dev/null 2>&1; then ")
            append("(busybox unzip -o \"$escapedZip\" -d \"$escapedDest\" || tar -xf \"$escapedZip\" -C \"$escapedDest\"); ")
            append("else ")
            append("tar -xf \"$escapedZip\" -C \"$escapedDest\"; ")
            append("fi")
        }
        return execute(cmd)
    }

    fun readFile(path: String): String {
        val trimmedPath = path.trim()
        if (trimmedPath.isEmpty()) return "Error: Path file kosong."
        val escapedPath = trimmedPath.replace("'", "'\\''")
        return execute("cat '$escapedPath'", 15L)
    }

    fun writeFile(path: String, content: String): String {
        val trimmedPath = path.trim()
        if (trimmedPath.isEmpty()) return "Error: Path file kosong."
        val parentDir = File(trimmedPath).parent
        if (!parentDir.isNullOrBlank()) {
            execute("mkdir -p '$parentDir'")
        }
        val b64 = android.util.Base64.encodeToString(content.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
        return execute("echo '$b64' | base64 -d > '$trimmedPath'")
    }

    fun createGodotProject(projectName: String, files: Map<String, String>): String {
        val safeName = projectName.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_")
        execute("mkdir -p /sdcard/$safeName")
        val results = mutableListOf<String>()
        results.add("Direktori: /sdcard/$safeName")

        for ((filename, content) in files) {
            val safeFile = filename.trim().removePrefix("/").replace("..", "")
            val targetPath = "/sdcard/$safeName/$safeFile"
            val out = writeFile(targetPath, content)
            results.add("File $safeFile: $out")
        }
        return results.joinToString("\n")
    }

    fun runNodeScript(path: String): String {
        val cleanPath = path.trim()
        if (cleanPath.isEmpty()) return "Error: Path file JavaScript kosong."
        val escapedPath = cleanPath.replace("'", "'\\''")
        val checkNodeCmd = "NODE_BIN=$(command -v node || echo /data/data/com.termux/files/usr/bin/node); " +
            "if [ ! -x \"\$NODE_BIN\" ]; then echo 'Error: Node.js tidak tersedia. Install via Termux: pkg install nodejs.'; exit 127; fi"
        val workingDir = File(cleanPath).parent?.takeIf { it.isNotBlank() } ?: "/sdcard"
        val escapedDir = workingDir.replace("\"", "\\\"")
        return executeBatch(
            listOf(
                checkNodeCmd,
                "mkdir -p \"$escapedDir\" && cd \"$escapedDir\"",
                "\"\$NODE_BIN\" '$escapedPath'"
            )
        )
    }

    fun downloadWithCurl(url: String, dest: String): String {
        val cleanUrl = url.trim()
        val cleanDest = dest.trim()
        if (cleanUrl.isEmpty() || cleanDest.isEmpty()) {
            return "Error: Format curl_download harus '<url> <dest>'."
        }
        val escapedUrl = cleanUrl.replace("'", "'\\''")
        val escapedDest = cleanDest.replace("'", "'\\''")
        val parentDir = File(cleanDest).parent?.takeIf { it.isNotBlank() }
        val mkdirCmd = if (parentDir != null) {
            val escapedParent = parentDir.replace("'", "'\\''")
            "mkdir -p '$escapedParent'"
        } else {
            "true"
        }
        return executeBatch(
            listOf(
                "$mkdirCmd && curl -L -o '$escapedDest' '$escapedUrl' && ls -la '$escapedDest'"
            )
        )
    }

    fun installTermuxPackage(pkgName: String): String {
        val cleanPkg = pkgName.trim()
        if (cleanPkg.isEmpty()) return "Error: Nama paket Termux kosong."
        if (!isTermuxInstalled()) {
            return "Error: Termux tidak tersedia di perangkat ini."
        }
        if (!Regex("""^[a-zA-Z0-9._+\-]+$""").matches(cleanPkg)) {
            return "Error: Nama paket '$cleanPkg' mengandung karakter tidak valid."
        }
        return executeBatch(listOf("pkg install -y $cleanPkg"))
    }

    fun getDeviceInfo(): String {
        return executeBatch(listOf("getprop ro.build.version.release; free -m; df -h /data"))
    }

    fun sendAndroidIntent(action: String, data: String? = null): String {
        val cleanAction = action.trim()
        if (cleanAction.isEmpty()) return "Error: Action Android Intent kosong."
        val escapedAction = cleanAction.replace("'", "'\\''")
        val cleanData = data?.trim().orEmpty()
        val cmd = if (cleanData.isNotEmpty()) {
            val escapedData = cleanData.replace("'", "'\\''")
            "am start -a '$escapedAction' -d '$escapedData'"
        } else {
            "am start -a '$escapedAction'"
        }
        return executeBatch(listOf(cmd))
    }

    fun captureScreenshot(path: String): String {
        val cleanPath = path.trim()
        if (cleanPath.isEmpty()) return "Error: Path output screenshot kosong."
        val escapedPath = cleanPath.replace("'", "'\\''")
        val parentDir = File(cleanPath).parent?.takeIf { it.isNotBlank() }
        val mkdirCmd = if (parentDir != null) {
            val escapedParent = parentDir.replace("'", "'\\''")
            "mkdir -p '$escapedParent'"
        } else {
            "true"
        }
        return executeBatch(
            listOf(
                "$mkdirCmd && screencap -p '$escapedPath' && ls -la '$escapedPath'"
            )
        )
    }

    fun inputTap(x: Int, y: Int): String {
        return executeBatch(listOf("input tap $x $y"))
    }

    fun inputSwipe(x1: Int, y1: Int, x2: Int, y2: Int): String {
        return executeBatch(listOf("input swipe $x1 $y1 $x2 $y2"))
    }

    fun makeDirectory(path: String): String {
        val cleanPath = path.trim()
        if (cleanPath.isEmpty()) return "Error: Path direktori untuk mkdir kosong."
        val escapedPath = cleanPath.replace("'", "'\\''")
        return executeBatch(listOf("mkdir -p '$escapedPath' && ls -ld '$escapedPath'"))
    }

    fun deletePath(path: String): String {
        val cleanPath = path.trim()
        if (cleanPath.isEmpty()) return "Error: Path untuk delete_file kosong."
        if (cleanPath == "/" || cleanPath == "/*") {
            return "Error: Tidak diizinkan menghapus root filesystem '$cleanPath'."
        }
        val escapedPath = cleanPath.replace("'", "'\\''")
        return executeBatch(listOf("rm -rf '$escapedPath' && echo \"Berhasil menghapus '$escapedPath'\""))
    }

    fun movePath(src: String, dest: String): String {
        val cleanSrc = src.trim()
        val cleanDest = dest.trim()
        if (cleanSrc.isEmpty() || cleanDest.isEmpty()) {
            return "Error: Format move_file harus '<src>\\n<dest>'."
        }
        val escapedSrc = cleanSrc.replace("'", "'\\''")
        val escapedDest = cleanDest.replace("'", "'\\''")
        val parentDir = File(cleanDest).parent?.takeIf { it.isNotBlank() }
        val mkdirCmd = if (parentDir != null) {
            val escapedParent = parentDir.replace("'", "'\\''")
            "mkdir -p '$escapedParent'"
        } else {
            "true"
        }
        return executeBatch(listOf("$mkdirCmd && mv '$escapedSrc' '$escapedDest' && ls -ld '$escapedDest'"))
    }

    fun copyPath(src: String, dest: String): String {
        val cleanSrc = src.trim()
        val cleanDest = dest.trim()
        if (cleanSrc.isEmpty() || cleanDest.isEmpty()) {
            return "Error: Format copy_file harus '<src>\\n<dest>'."
        }
        val escapedSrc = cleanSrc.replace("'", "'\\''")
        val escapedDest = cleanDest.replace("'", "'\\''")
        val parentDir = File(cleanDest).parent?.takeIf { it.isNotBlank() }
        val mkdirCmd = if (parentDir != null) {
            val escapedParent = parentDir.replace("'", "'\\''")
            "mkdir -p '$escapedParent'"
        } else {
            "true"
        }
        return executeBatch(listOf("$mkdirCmd && cp -r '$escapedSrc' '$escapedDest' && ls -ld '$escapedDest'"))
    }

    fun getFileInfo(path: String): String {
        val cleanPath = path.trim()
        if (cleanPath.isEmpty()) return "Error: Path file untuk get_file_info kosong."
        val escapedPath = cleanPath.replace("'", "'\\''")
        return executeBatch(listOf("stat '$escapedPath' 2>&1 || ls -ld '$escapedPath'"))
    }

    fun findFiles(dir: String, pattern: String): String {
        val cleanDir = dir.trim().ifBlank { "/sdcard" }
        val cleanPattern = pattern.trim()
        if (cleanPattern.isEmpty()) return "Error: Pattern untuk find_files kosong."
        val escapedDir = cleanDir.replace("'", "'\\''")
        val escapedPattern = cleanPattern.replace("'", "'\\''")
        val out = executeBatch(listOf("find '$escapedDir' -name '$escapedPattern' 2>/dev/null | head -n 200"))
        return if (out.contains("Perintah berhasil dieksekusi tanpa output", ignoreCase = true)) {
            "Tidak ada file yang cocok dengan '$cleanPattern' di '$cleanDir'."
        } else {
            out
        }
    }

    fun appendToFile(path: String, content: String): String {
        val cleanPath = path.trim()
        if (cleanPath.isEmpty()) return "Error: Path file untuk append_file kosong."
        val escapedPath = cleanPath.replace("'", "'\\''")
        val parentDir = File(cleanPath).parent?.takeIf { it.isNotBlank() }
        val mkdirCmd = if (parentDir != null) {
            val escapedParent = parentDir.replace("'", "'\\''")
            "mkdir -p '$escapedParent'"
        } else {
            "true"
        }
        val payload = if (content.endsWith("\n")) content else "$content\n"
        val b64 = android.util.Base64.encodeToString(
            payload.toByteArray(Charsets.UTF_8),
            android.util.Base64.NO_WRAP
        )
        return executeBatch(
            listOf("$mkdirCmd && echo '$b64' | base64 -d >> '$escapedPath' && ls -la '$escapedPath'")
        )
    }

    fun truncateFile(path: String): String {
        val cleanPath = path.trim()
        if (cleanPath.isEmpty()) return "Error: Path file untuk truncate_file kosong."
        val escapedPath = cleanPath.replace("'", "'\\''")
        val parentDir = File(cleanPath).parent?.takeIf { it.isNotBlank() }
        val mkdirCmd = if (parentDir != null) {
            val escapedParent = parentDir.replace("'", "'\\''")
            "mkdir -p '$escapedParent'"
        } else {
            "true"
        }
        return executeBatch(listOf("$mkdirCmd && : > '$escapedPath' && ls -la '$escapedPath'"))
    }

    fun getEnvVar(varName: String): String {
        val cleanVar = varName.trim()
        if (cleanVar.isEmpty()) return "Error: Nama variabel env untuk get_env kosong."
        if (!Regex("""^[a-zA-Z_][a-zA-Z0-9_]*$""").matches(cleanVar)) {
            return "Error: Nama variabel env '$cleanVar' tidak valid."
        }
        val out = executeBatch(listOf("echo \"\$${cleanVar}\""))
        return if (out.contains("Perintah berhasil dieksekusi tanpa output", ignoreCase = true)) {
            "(Variabel lingkungan '$cleanVar' kosong atau tidak diset)"
        } else {
            out
        }
    }

    fun listProcesses(): String {
        return executeBatch(listOf("ps -ef 2>/dev/null || ps -A 2>/dev/null || ps"))
    }

    fun killProcess(pid: Int): String {
        if (pid <= 0) return "Error: PID tidak valid ($pid). Harus bilangan bulat > 0."
        return executeBatch(listOf("kill -9 $pid && echo \"Proses PID $pid berhasil dimatikan.\""))
    }

    fun getNetworkInfo(): String {
        return executeBatch(listOf("ip addr && (iwconfig 2>/dev/null || true)"))
    }

    fun openApp(packageName: String): String {
        val cleanPkg = packageName.trim()
        if (cleanPkg.isEmpty()) return "Error: Nama package untuk open_app kosong."
        if (!Regex("""^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z0-9_]+)+$""").matches(cleanPkg)) {
            return "Error: Nama package '$cleanPkg' tidak valid."
        }
        val escapedPkg = cleanPkg.replace("'", "'\\''")
        return executeBatch(listOf("monkey -p '$escapedPkg' -c android.intent.category.LAUNCHER 1"))
    }

    fun getInstalledApps(): String {
        val out = executeBatch(listOf("pm list packages -3"))
        return if (out.contains("Perintah berhasil dieksekusi tanpa output", ignoreCase = true)) {
            "(Tidak ada aplikasi pihak ketiga yang ditemukan)"
        } else {
            out
        }
    }
}
