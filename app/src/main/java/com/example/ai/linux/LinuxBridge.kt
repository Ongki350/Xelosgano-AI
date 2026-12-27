package com.example.ai.linux

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.system.Os
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Bridge eksekusi Linux nyata untuk Xelosgano AI.
 * Mendukung dua engine:
 * 1) Non-Root PRoot (`libproot.so` + `libproot-loader.so` dari `nativeLibraryDir`, aman terhadap W^X).
 * 2) Root Chroot (`su` + `chroot` dengan bind-mount `/proc`, `/sys`, `/dev`, `/dev/pts`).
 *
 * File ini terpisah penuh dari `RootShellExecutor.kt` dan file inti AI.
 */
object LinuxBridge {
    private const val TAG = "LinuxBridge"
    private const val DEFAULT_TIMEOUT_SEC = 120L

    private const val LIB_PROOT = "libproot.so"
    private const val LIB_PROOT_LOADER = "libproot-loader.so"
    private const val LIB_PROOT_LOADER32 = "libproot-loader32.so"
    private const val LIB_TALLOC = "libtalloc.so"
    private const val CHROOT_PATH = "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"

    private val ANSI_ESCAPE_REGEX = Regex("""\u001B\[[0-9;]*[A-Za-z]""")
    private val DANGEROUS_HOST_PATTERNS = listOf(
        ":(){ :|:& };:",
        "mkfs.",
        "dd if=/dev/zero of=/dev/block",
        "format /data",
        "format /system"
    )

    @Volatile
    private var rootCached: Boolean? = null
    @Volatile
    private var suBlocked: Boolean = false

    private val activeProcess = AtomicReference<Process?>(null)

    fun linuxBaseDir(context: Context): File = File(context.filesDir, "linux").apply { mkdirs() }

    fun rootfsDir(context: Context): File = File(linuxBaseDir(context), "rootfs")

    fun sharedHostDir(context: Context): File = File(linuxBaseDir(context), "shared").apply { mkdirs() }

    fun prootTmpDir(context: Context): File = File(context.cacheDir, "proot-tmp").apply { mkdirs() }

    fun primaryAbi(): String = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "arm64-v8a" }

    /**
     * Memeriksa kesiapan biner native PRoot, akses root, dan rootfs Linux di perangkat.
     */
    suspend fun inspectEnvironment(
        context: Context,
        forceRootRecheck: Boolean = false
    ): LinuxRuntimeInfo = withContext(Dispatchers.IO) {
        if (forceRootRecheck) {
            rootCached = null
            suBlocked = false
        }
        val nativeDir = context.applicationInfo.nativeLibraryDir.orEmpty()
        val prootFile = File(nativeDir, LIB_PROOT)
        val loaderFile = File(nativeDir, LIB_PROOT_LOADER)
        val loader32File = File(nativeDir, LIB_PROOT_LOADER32)
        val tallocFile = File(nativeDir, LIB_TALLOC)

        val rootAvailable = checkRootCached()
        val rootfs = rootfsDir(context)
        val shellPath = findRootfsShell(rootfs)
        val rootfsInstalled = shellPath.isNotEmpty()
        val distroName = if (rootfsInstalled) readDistroName(rootfs) else ""
        val dnsReady = File(rootfs, "etc/resolv.conf").let { it.exists() && it.length() > 0L }
        val prootVersion = if (prootFile.exists() && prootFile.canExecute()) {
            probeProotVersion(prootFile, nativeDir, prootTmpDir(context))
        } else {
            ""
        }

        val info = LinuxRuntimeInfo(
            abi = primaryAbi(),
            nativeLibDir = nativeDir,
            hasProotBinary = prootFile.exists() && prootFile.canExecute(),
            prootPath = prootFile.absolutePath,
            hasProotLoader = loaderFile.exists() && loaderFile.canExecute(),
            prootLoaderPath = loaderFile.absolutePath,
            hasProotLoader32 = loader32File.exists() && loader32File.canExecute(),
            prootLoader32Path = loader32File.absolutePath,
            hasTallocLib = tallocFile.exists(),
            tallocPath = tallocFile.absolutePath,
            isRootAvailable = rootAvailable,
            rootfsDir = rootfs.absolutePath,
            rootfsInstalled = rootfsInstalled,
            rootfsShellPath = shellPath,
            rootfsDistroName = distroName.ifBlank { if (rootfsInstalled) "Linux Rootfs" else "" },
            rootfsSizeBytes = if (rootfsInstalled) estimateDirectoryBytes(rootfs, limitEntries = 4000) else 0L,
            hasDnsConfig = dnsReady,
            prootVersionOutput = prootVersion
        )
        LinuxEnvironmentRepository.updateRuntimeInfo(info)
        info
    }

    /**
     * Mengimpor archive rootfs (`.tar.gz` atau `.tar`) yang dipilih pengguna lewat Android SAF.
     * Tidak membutuhkan izin penyimpanan luas (Play Policy compliant).
     */
    suspend fun installRootfsFromUri(
        context: Context,
        uri: Uri,
        onProgress: (RootfsInstallProgress) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        val target = rootfsDir(context)
        val progress = { entries: Int, current: String, status: String ->
            val p = RootfsInstallProgress(
                isRunning = true,
                extractedEntries = entries,
                currentFile = current,
                statusText = status
            )
            LinuxEnvironmentRepository.setInstallProgress(p)
            onProgress(p)
        }
        try {
            progress(0, "", "Menyiapkan folder rootfs...")
            if (target.exists()) {
                deleteRecursivelySafe(target)
            }
            target.mkdirs()

            val stream = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(IOException("Gagal membuka file archive rootfs."))

            val summary = stream.use { input ->
                LinuxTarExtractor.extractArchive(
                    rawStream = input,
                    destDir = target,
                    onProgress = { count, current ->
                        progress(count, current, "Mengekstrak $count item...")
                    }
                )
            }

            ensureRootfsBootstrap(context, target)
            val info = inspectEnvironment(context)
            if (!info.rootfsInstalled) {
                val msg = "Archive berhasil diekstrak (${summary.filesExtracted} file), tetapi /bin/sh atau /bin/bash tidak ditemukan. Pastikan ini adalah rootfs Linux yang valid."
                LinuxEnvironmentRepository.setError(msg)
                LinuxEnvironmentRepository.addLog(msg, isError = true)
                return@withContext Result.failure(IllegalStateException(msg))
            }

            val msg = "Rootfs ${info.rootfsDistroName} siap (${summary.filesExtracted} file, ${summary.dirsCreated} folder, ${summary.linksCreated} link)."
            LinuxEnvironmentRepository.setError(null)
            LinuxEnvironmentRepository.addLog(msg)
            Result.success(msg)
        } catch (t: Throwable) {
            Log.e(TAG, "Gagal memasang rootfs: ${t.message}", t)
            val msg = "Gagal mengekstrak rootfs: ${t.message ?: t.javaClass.simpleName}"
            LinuxEnvironmentRepository.setError(msg)
            LinuxEnvironmentRepository.addLog(msg, isError = true)
            Result.failure(t)
        } finally {
            LinuxEnvironmentRepository.setInstallProgress(RootfsInstallProgress(isRunning = false))
        }
    }

    /**
     * Membuat/memperbaiki file konfigurasi penting di dalam rootfs (`/etc/resolv.conf`, `/etc/hosts`, dll.).
     */
    suspend fun repairRootfsConfig(context: Context): String = withContext(Dispatchers.IO) {
        val rootfs = rootfsDir(context)
        if (!rootfs.exists()) {
            return@withContext "Error: Folder rootfs belum ada. Impor rootfs terlebih dahulu."
        }
        ensureRootfsBootstrap(context, rootfs)
        inspectEnvironment(context)
        val msg = "Konfigurasi rootfs diperbaiki (/etc/resolv.conf, /etc/hosts, /root, /tmp, /host)."
        LinuxEnvironmentRepository.addLog(msg)
        msg
    }

    suspend fun removeRootfs(context: Context): Boolean = withContext(Dispatchers.IO) {
        cancelRunningProcess()
        val rootfs = rootfsDir(context)
        if (checkRootCached()) {
            // Lepas bind-mount root chroot bila masih terpasang sebelum menghapus folder
            runCatching { unmountRootChrootPoints(rootfs) }
        }
        val deleted = if (rootfs.exists()) deleteRecursivelySafe(rootfs) else true
        inspectEnvironment(context)
        LinuxEnvironmentRepository.addLog(
            if (deleted) "Rootfs Linux berhasil dihapus." else "Sebagian file rootfs gagal dihapus.",
            isError = !deleted
        )
        deleted
    }

    /**
     * Menjalankan perintah Linux secara nyata melalui PRoot (Non-Root) atau Chroot (Root).
     */
    suspend fun executeCommand(
        context: Context,
        command: String,
        preferredMode: LinuxMode = LinuxEnvironmentRepository.selectedMode.value,
        workingDir: String = LinuxEnvironmentRepository.workingDir.value,
        bindHostStorage: Boolean = LinuxEnvironmentRepository.bindHostStorage.value,
        timeoutSec: Long = DEFAULT_TIMEOUT_SEC
    ): LinuxExecResult = withContext(Dispatchers.IO) {
        val cleanCmd = command.trim()
        if (cleanCmd.isEmpty()) {
            return@withContext LinuxExecResult(
                command = command,
                stdout = "",
                stderr = "Perintah kosong.",
                exitCode = -1,
                engineUsed = LinuxEngine.NONE,
                durationMs = 0L,
                workingDir = workingDir
            )
        }
        if (isDangerousHostCommand(cleanCmd)) {
            val blocked = "Perintah diblokir oleh filter keamanan Linux Sandbox."
            return@withContext LinuxExecResult(
                command = cleanCmd,
                stdout = "",
                stderr = blocked,
                exitCode = 126,
                engineUsed = LinuxEngine.NONE,
                durationMs = 0L,
                workingDir = workingDir
            )
        }

        val info = inspectEnvironment(context)
        val engine = info.resolveEngine(preferredMode)
        if (engine == LinuxEngine.NONE) {
            val missing = info.missingRequirements(preferredMode).joinToString("\n• ", prefix = "• ")
            val msg = "Linux Sandbox belum siap untuk mode ${preferredMode.label}:\n$missing\n\nLihat PANDUAN_UNDUH_LINUX.md untuk langkah unduh & build."
            LinuxEnvironmentRepository.setError(msg)
            return@withContext LinuxExecResult(
                command = cleanCmd,
                stdout = "",
                stderr = msg,
                exitCode = 127,
                engineUsed = LinuxEngine.NONE,
                durationMs = 0L,
                workingDir = workingDir
            )
        }

        val safeCwd = workingDir.trim().ifBlank { "/root" }.let { if (it.startsWith("/")) it else "/$it" }
        LinuxEnvironmentRepository.setExecuting(true)
        LinuxEnvironmentRepository.setError(null)
        LinuxEnvironmentRepository.addLog("$ $cleanCmd", isCommand = true)

        val startMs = System.currentTimeMillis()
        val result = try {
            when (engine) {
                LinuxEngine.PROOT_NON_ROOT -> runViaProot(
                    context = context,
                    info = info,
                    command = cleanCmd,
                    workingDir = safeCwd,
                    bindHostStorage = bindHostStorage,
                    timeoutSec = timeoutSec
                )
                LinuxEngine.ROOT_CHROOT -> runViaRootChroot(
                    context = context,
                    info = info,
                    command = cleanCmd,
                    workingDir = safeCwd,
                    bindHostStorage = bindHostStorage,
                    timeoutSec = timeoutSec
                )
                LinuxEngine.NONE -> throw IllegalStateException("Engine Linux tidak tersedia")
            }
        } catch (t: Throwable) {
            val dur = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            LinuxExecResult(
                command = cleanCmd,
                stdout = "",
                stderr = "Error eksekusi (${engine.displayName}): ${t.message ?: t.javaClass.simpleName}",
                exitCode = -1,
                engineUsed = engine,
                durationMs = dur,
                workingDir = safeCwd
            )
        } finally {
            activeProcess.set(null)
            LinuxEnvironmentRepository.setExecuting(false)
        }

        LinuxEnvironmentRepository.updateLastResult(result)
        LinuxEnvironmentRepository.addLog(
            text = result.combinedOutput(),
            isError = !result.isSuccess,
            exitCode = result.exitCode,
            durationMs = result.durationMs
        )
        result
    }

    /**
     * Menjalankan skrip multi-baris di dalam `/tmp` rootfs Linux.
     */
    suspend fun executeScript(
        context: Context,
        scriptContent: String,
        preferredMode: LinuxMode = LinuxEnvironmentRepository.selectedMode.value,
        timeoutSec: Long = DEFAULT_TIMEOUT_SEC
    ): LinuxExecResult = withContext(Dispatchers.IO) {
        val cleanScript = scriptContent.trim()
        if (cleanScript.isEmpty()) {
            return@withContext LinuxExecResult(
                command = "(script)",
                stdout = "",
                stderr = "Skrip kosong.",
                exitCode = -1,
                engineUsed = LinuxEngine.NONE,
                durationMs = 0L,
                workingDir = LinuxEnvironmentRepository.workingDir.value
            )
        }
        val tmpDir = File(rootfsDir(context), "tmp").apply { mkdirs() }
        val scriptName = "xelos_script_${System.currentTimeMillis()}.sh"
        val hostScriptFile = File(tmpDir, scriptName)
        val guestScriptPath = "/tmp/$scriptName"
        val normalized = if (cleanScript.startsWith("#!")) cleanScript else "#!/bin/sh\n$cleanScript"
        hostScriptFile.writeText(normalized + "\n", Charsets.UTF_8)
        runCatching { Os.chmod(hostScriptFile.absolutePath, 0x1ED) } // 0755
        try {
            executeCommand(
                context = context,
                command = "sh '$guestScriptPath'",
                preferredMode = preferredMode,
                timeoutSec = timeoutSec
            )
        } finally {
            runCatching { hostScriptFile.delete() }
        }
    }

    /**
     * Membaca file di dalam rootfs Linux secara aman (terkunci di dalam rootfs).
     */
    fun readGuestFile(context: Context, guestPath: String): Result<String> {
        val file = resolveSafeGuestFile(context, guestPath)
            ?: return Result.failure(SecurityException("Path tidak valid atau keluar dari sandbox rootfs."))
        if (!file.exists() || !file.isFile) {
            return Result.failure(IOException("File '$guestPath' tidak ditemukan di dalam rootfs."))
        }
        return runCatching { file.readText(Charsets.UTF_8) }
    }

    /**
     * Menulis file teks di dalam rootfs Linux secara aman (terkunci di dalam rootfs).
     */
    fun writeGuestFile(context: Context, guestPath: String, content: String): Result<String> {
        val file = resolveSafeGuestFile(context, guestPath)
            ?: return Result.failure(SecurityException("Path tidak valid atau keluar dari sandbox rootfs."))
        return runCatching {
            file.parentFile?.mkdirs()
            file.writeText(content, Charsets.UTF_8)
            "Berhasil menulis ${content.toByteArray(Charsets.UTF_8).size} byte ke $guestPath"
        }
    }

    /**
     * Helper instalasi paket otomatis mendeteksi `apk` (Alpine), `apt-get` (Debian/Ubuntu), atau `pacman`.
     */
    suspend fun installPackage(
        context: Context,
        packageName: String,
        preferredMode: LinuxMode = LinuxEnvironmentRepository.selectedMode.value
    ): LinuxExecResult {
        val cleanPkg = packageName.trim()
        if (!Regex("""^[a-zA-Z0-9._+\-]+(\s+[a-zA-Z0-9._+\-]+)*$""").matches(cleanPkg)) {
            return LinuxExecResult(
                command = "install_pkg $cleanPkg",
                stdout = "",
                stderr = "Nama paket '$cleanPkg' mengandung karakter tidak valid.",
                exitCode = 2,
                engineUsed = LinuxEngine.NONE,
                durationMs = 0L,
                workingDir = LinuxEnvironmentRepository.workingDir.value
            )
        }
        val cmd = """
            export PATH="$CHROOT_PATH${'$'}{PATH:+:${'$'}PATH}"
            DISTRO_ID=""
            if [ -r /etc/os-release ]; then
                DISTRO_ID="${'$'}(sed -n 's/^ID=//p' /etc/os-release | head -n 1 | tr -d "\"'" | tr '[:upper:]' '[:lower:]')"
            fi
            case "${'$'}DISTRO_ID" in
                alpine)
                    if [ -x /sbin/apk ]; then
                        /sbin/apk add --no-cache $cleanPkg
                    else
                        apk add --no-cache $cleanPkg
                    fi
                    RC=${'$'}?
                    ;;
                debian|ubuntu|kali|raspbian|linuxmint)
                    DEBIAN_FRONTEND=noninteractive apt-get update && DEBIAN_FRONTEND=noninteractive apt-get install -y $cleanPkg
                    RC=${'$'}?
                    ;;
                arch|manjaro|endeavouros)
                    pacman -Sy --noconfirm $cleanPkg
                    RC=${'$'}?
                    ;;
                *)
                    if [ -x /sbin/apk ]; then
                        /sbin/apk add --no-cache $cleanPkg
                        RC=${'$'}?
                    elif [ -x /usr/bin/apt-get ]; then
                        DEBIAN_FRONTEND=noninteractive apt-get update && DEBIAN_FRONTEND=noninteractive apt-get install -y $cleanPkg
                        RC=${'$'}?
                    elif [ -x /usr/bin/pacman ]; then
                        pacman -Sy --noconfirm $cleanPkg
                        RC=${'$'}?
                    else
                        echo "Error: package manager tidak ditemukan (distro='${'$'}DISTRO_ID', PATH=${'$'}PATH)." >&2
                        RC=127
                    fi
                    ;;
            esac
            if [ "${'$'}RC" -eq 127 ]; then
                echo "Debug install_pkg: exit=127 distro='${'$'}DISTRO_ID' PATH=${'$'}PATH apk_exec=${'$'}([ -x /sbin/apk ] && echo yes || echo no)" >&2
                ls -l /sbin/apk 2>&1 || true
            fi
            exit "${'$'}RC"
        """.trimIndent()
        return executeCommand(context, cmd, preferredMode, timeoutSec = 300L)
    }

    fun cancelRunningProcess() {
        val proc = activeProcess.getAndSet(null) ?: return
        runCatching { proc.destroyForcibly() }
        LinuxEnvironmentRepository.setExecuting(false)
        LinuxEnvironmentRepository.addLog("Proses Linux dihentikan paksa.", isError = true)
    }

    private fun runViaProot(
        context: Context,
        info: LinuxRuntimeInfo,
        command: String,
        workingDir: String,
        bindHostStorage: Boolean,
        timeoutSec: Long
    ): LinuxExecResult {
        val startMs = System.currentTimeMillis()
        val rootfs = info.rootfsDir
        val tmpHost = prootTmpDir(context).apply { mkdirs() }
        val sharedDir = sharedHostDir(context).apply { mkdirs() }
        val shell = info.rootfsShellPath.ifBlank { "/bin/sh" }
        val shellArgs = if (shell.endsWith("bash")) listOf(shell, "-l", "-c", command) else listOf(shell, "-c", command)

        val args = mutableListOf(
            info.prootPath,
            "--kill-on-exit",
            "--link2symlink",
            "-0",
            "-r", rootfs,
            "-b", "/dev",
            "-b", "/proc",
            "-b", "/sys",
            "-b", "/dev/urandom:/dev/random",
            "-b", "${tmpHost.absolutePath}:/dev/shm",
            "-b", "${sharedDir.absolutePath}:/host"
        )
        if (bindHostStorage) {
            val sdcard = Environment.getExternalStorageDirectory()
            if (sdcard.exists() && sdcard.canRead()) {
                args += listOf("-b", "${sdcard.absolutePath}:/sdcard")
            }
        }
        args += listOf(
            "-w", workingDir,
            "/usr/bin/env", "-i",
            "HOME=/root",
            "USER=root",
            "TERM=xterm",
            "LANG=C.UTF-8",
            "PATH=$CHROOT_PATH"
        )
        args += shellArgs

        val pb = ProcessBuilder(args)
        pb.directory(context.filesDir)
        val env = pb.environment()
        env["PROOT_TMP_DIR"] = tmpHost.absolutePath
        env["PROOT_LOADER"] = info.prootLoaderPath
        if (info.hasProotLoader32) {
            env["PROOT_LOADER_32"] = info.prootLoader32Path
        }
        env["LD_LIBRARY_PATH"] = info.nativeLibDir
        env["HOME"] = "/root"
        env["TERM"] = "xterm-256color"

        return executeProcess(pb, command, LinuxEngine.PROOT_NON_ROOT, workingDir, startMs, timeoutSec)
    }

    private fun runViaRootChroot(
        context: Context,
        info: LinuxRuntimeInfo,
        command: String,
        workingDir: String,
        bindHostStorage: Boolean,
        timeoutSec: Long
    ): LinuxExecResult {
        val startMs = System.currentTimeMillis()
        val rootfs = info.rootfsDir
        val sharedDir = sharedHostDir(context).apply { mkdirs() }
        val shell = info.rootfsShellPath.ifBlank { "/bin/sh" }
        val escapedRootfs = shellSingleQuote(rootfs)
        val escapedShared = shellSingleQuote(sharedDir.absolutePath)
        val escapedCwd = shellSingleQuote(workingDir)
        val shellFlag = if (shell.endsWith("bash")) "-l -c" else "-c"
        val heredocMarker = if (command.contains("__XELOS_EOF__")) {
            "__XELOS_EOF_${System.nanoTime()}__"
        } else {
            "__XELOS_EOF__"
        }

        val sdcardMount = if (bindHostStorage) {
            val sdcard = Environment.getExternalStorageDirectory().absolutePath
            val escapedSd = shellSingleQuote(sdcard)
            """
            mkdir -p $escapedRootfs/sdcard
            grep -qsF " $rootfs/sdcard " /proc/mounts || mount_ignore_busy -o bind $escapedSd $escapedRootfs/sdcard
            """.trimIndent()
        } else ""

        val finalScript = buildString {
            appendLine("mount_ignore_busy() {")
            appendLine("    _MERR=\$(mount \"\$@\" 2>&1) || {")
            appendLine("        case \"\$_MERR\" in")
            appendLine("            *\"busy\"*|*\"Busy\"*|*\"already mounted\"*) ;;")
            appendLine("            *) [ -n \"\$_MERR\" ] && echo \"\$_MERR\" >&2 ;;")
            appendLine("        esac")
            appendLine("    }")
            appendLine("}")
            appendLine("mkdir -p $escapedRootfs/proc $escapedRootfs/sys $escapedRootfs/dev $escapedRootfs/dev/pts $escapedRootfs/host $escapedRootfs/tmp")
            appendLine("chmod 1777 $escapedRootfs/tmp 2>/dev/null || true")
            appendLine("grep -qsF \" $rootfs/proc \" /proc/mounts || mount_ignore_busy -t proc proc $escapedRootfs/proc")
            appendLine("grep -qsF \" $rootfs/sys \" /proc/mounts || mount_ignore_busy -t sysfs sysfs $escapedRootfs/sys")
            appendLine("grep -qsF \" $rootfs/dev \" /proc/mounts || mount_ignore_busy -o bind /dev $escapedRootfs/dev")
            appendLine("[ -c $escapedRootfs/dev/null ] || mknod $escapedRootfs/dev/null c 1 3 2>/dev/null || true")
            appendLine("chmod 666 $escapedRootfs/dev/null 2>/dev/null || true")
            appendLine("[ -c $escapedRootfs/dev/urandom ] || mknod $escapedRootfs/dev/urandom c 1 9 2>/dev/null || true")
            appendLine("chmod 666 $escapedRootfs/dev/urandom 2>/dev/null || true")
            appendLine("grep -qsF \" $rootfs/dev/pts \" /proc/mounts || mount_ignore_busy -o bind /dev/pts $escapedRootfs/dev/pts")
            appendLine("grep -qsF \" $rootfs/host \" /proc/mounts || mount_ignore_busy -o bind $escapedShared $escapedRootfs/host")
            if (sdcardMount.isNotBlank()) appendLine(sdcardMount)
            appendLine("TMP_NAME=\".xelos_exec_\$\$.sh\"")
            appendLine("TMP_CMD=$escapedRootfs/tmp/\"\$TMP_NAME\"")
            appendLine("cat <<'$heredocMarker' > \"\$TMP_CMD\"")
            appendLine("export HOME=/root")
            appendLine("export PATH=$CHROOT_PATH\${PATH:+:\$PATH}")
            appendLine("export TERM=xterm")
            appendLine("mkdir -p /tmp 2>/dev/null || true")
            appendLine("chmod 1777 /tmp 2>/dev/null || true")
            appendLine("cd $escapedCwd 2>/dev/null || cd /")
            appendLine(command)
            appendLine(heredocMarker)
            appendLine("chmod 700 \"\$TMP_CMD\"")
            appendLine("chroot $escapedRootfs /usr/bin/env -i HOME=/root USER=root PATH=$CHROOT_PATH TERM=xterm LANG=C.UTF-8 $shell $shellFlag \"/tmp/\$TMP_NAME\"")
            appendLine("RC=\$?")
            appendLine("if [ \"\$RC\" -eq 127 ]; then")
            appendLine("    echo \"Debug chroot: exit=127 PATH=$CHROOT_PATH\" >&2")
            appendLine("fi")
            appendLine("rm -f \"\$TMP_CMD\"")
            appendLine("exit \$RC")
        }
        val pb = ProcessBuilder("su", "-c", finalScript)
        return executeProcess(pb, command, LinuxEngine.ROOT_CHROOT, workingDir, startMs, timeoutSec)
    }

    private fun executeProcess(
        pb: ProcessBuilder,
        command: String,
        engine: LinuxEngine,
        workingDir: String,
        startMs: Long,
        timeoutSec: Long
    ): LinuxExecResult {
        val process = pb.start()
        activeProcess.set(process)

        val stdoutBuf = StringBuilder()
        val stderrBuf = StringBuilder()

        val outThread = Thread {
            runCatching {
                process.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    val chunk = CharArray(2048)
                    var n = reader.read(chunk)
                    while (n >= 0 && stdoutBuf.length < 128_000) {
                        stdoutBuf.append(chunk, 0, n)
                        n = reader.read(chunk)
                    }
                }
            }
        }.apply { isDaemon = true; start() }

        val errThread = Thread {
            runCatching {
                process.errorStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    val chunk = CharArray(2048)
                    var n = reader.read(chunk)
                    while (n >= 0 && stderrBuf.length < 64_000) {
                        stderrBuf.append(chunk, 0, n)
                        n = reader.read(chunk)
                    }
                }
            }
        }.apply { isDaemon = true; start() }

        val completed = process.waitFor(timeoutSec, TimeUnit.SECONDS)
        if (!completed) {
            process.destroyForcibly()
        }
        runCatching { outThread.join(1500L) }
        runCatching { errThread.join(1500L) }
        val exitCode = if (completed) runCatching { process.exitValue() }.getOrDefault(-1) else 124
        val durationMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)

        return LinuxExecResult(
            command = command,
            stdout = stripAnsi(stdoutBuf.toString()).trimEnd(),
            stderr = stripAnsi(stderrBuf.toString()).trimEnd(),
            exitCode = exitCode,
            engineUsed = engine,
            durationMs = durationMs,
            workingDir = workingDir,
            timedOut = !completed
        )
    }

    private fun ensureRootfsBootstrap(context: Context, rootfs: File) {
        listOf("etc", "root", "tmp", "proc", "sys", "dev", "dev/pts", "dev/shm", "host", "sdcard").forEach { rel ->
            File(rootfs, rel).mkdirs()
        }
        runCatching { Os.chmod(File(rootfs, "tmp").absolutePath, 0x3FF) } // 1777
        val resolv = File(rootfs, "etc/resolv.conf")
        if (!resolv.exists() || resolv.length() == 0L) {
            runCatching {
                resolv.writeText("nameserver 1.1.1.1\nnameserver 8.8.8.8\n", Charsets.UTF_8)
            }
        }
        val hosts = File(rootfs, "etc/hosts")
        if (!hosts.exists() || hosts.length() == 0L) {
            runCatching {
                hosts.writeText("127.0.0.1 localhost\n::1 localhost\n", Charsets.UTF_8)
            }
        }
        val passwd = File(rootfs, "etc/passwd")
        if (!passwd.exists()) {
            runCatching {
                passwd.writeText("root:x:0:0:root:/root:/bin/sh\nnobody:x:65534:65534:nobody:/:/sbin/nologin\n")
            }
        }
        val group = File(rootfs, "etc/group")
        if (!group.exists()) {
            runCatching { group.writeText("root:x:0:\nnobody:x:65534:\n") }
        }
        sharedHostDir(context)
    }

    private fun unmountRootChrootPoints(rootfs: File) {
        val base = shellSingleQuote(rootfs.absolutePath)
        val script = """
            umount $base/sdcard 2>/dev/null || true
            umount $base/host 2>/dev/null || true
            umount $base/dev/pts 2>/dev/null || true
            umount $base/dev 2>/dev/null || true
            umount $base/sys 2>/dev/null || true
            umount $base/proc 2>/dev/null || true
        """.trimIndent()
        val p = Runtime.getRuntime().exec(arrayOf("su", "-c", script))
        p.waitFor(5, TimeUnit.SECONDS)
        runCatching { p.destroyForcibly() }
    }

    private fun findRootfsShell(rootfs: File): String {
        if (!rootfs.exists()) return ""
        val candidates = listOf("/bin/bash", "/bin/sh", "/usr/bin/bash", "/usr/bin/sh")
        for (rel in candidates) {
            val f = File(rootfs, rel.trimStart('/'))
            val existsOrSymlink = f.exists() || runCatching { Os.lstat(f.absolutePath); true }.getOrDefault(false)
            if (existsOrSymlink) return rel
        }
        return ""
    }

    private fun readDistroName(rootfs: File): String {
        val osRelease = File(rootfs, "etc/os-release")
        if (!osRelease.exists()) return ""
        return runCatching {
            osRelease.readLines(Charsets.UTF_8)
                .firstOrNull { it.startsWith("PRETTY_NAME=") }
                ?.substringAfter("PRETTY_NAME=")
                ?.trim()
                ?.trim('"', '\'')
                .orEmpty()
        }.getOrDefault("")
    }

    private fun probeProotVersion(prootFile: File, nativeDir: String, tmpDir: File): String = runCatching {
        val pb = ProcessBuilder(prootFile.absolutePath, "--version")
        pb.environment()["LD_LIBRARY_PATH"] = nativeDir
        pb.environment()["PROOT_TMP_DIR"] = tmpDir.absolutePath
        pb.redirectErrorStream(true)
        val p = pb.start()
        val ok = p.waitFor(3, TimeUnit.SECONDS)
        val out = if (ok) p.inputStream.bufferedReader().use { it.readText() }.lineSequence().firstOrNull().orEmpty() else ""
        if (!ok) p.destroyForcibly()
        out.trim()
    }.getOrDefault("")

    private fun checkRootCached(): Boolean {
        rootCached?.let { return it }
        if (suBlocked) return false
        return try {
            val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
            val exited = p.waitFor(2, TimeUnit.SECONDS)
            val hasRoot = if (exited && p.exitValue() == 0) {
                p.inputStream.bufferedReader().use { it.readText() }.contains("uid=0")
            } else {
                p.destroyForcibly()
                false
            }
            rootCached = hasRoot
            hasRoot
        } catch (_: IOException) {
            suBlocked = true
            rootCached = false
            false
        } catch (_: Throwable) {
            rootCached = false
            false
        }
    }

    private fun resolveSafeGuestFile(context: Context, guestPath: String): File? {
        val rootfs = rootfsDir(context)
        val clean = guestPath.trim().replace('\\', '/').trimStart('/')
        if (clean.isEmpty()) return null
        val rootCanonical = rootfs.canonicalPath
        val candidate = File(rootfs, clean).canonicalFile
        return if (candidate.path == rootCanonical || candidate.path.startsWith("$rootCanonical/")) {
            candidate
        } else {
            null
        }
    }

    private fun estimateDirectoryBytes(dir: File, limitEntries: Int): Long {
        var total = 0L
        var seen = 0
        val stack = ArrayDeque<File>()
        stack.addLast(dir)
        while (stack.isNotEmpty() && seen < limitEntries) {
            val cur = stack.removeLast()
            val children = cur.listFiles() ?: continue
            for (child in children) {
                seen++
                val isLink = runCatching { (Os.lstat(child.absolutePath).st_mode and 0xF000) == 0xA000 }.getOrDefault(false)
                if (isLink) continue
                if (child.isDirectory) stack.addLast(child) else total += child.length()
                if (seen >= limitEntries) break
            }
        }
        return total
    }

    private fun deleteRecursivelySafe(target: File): Boolean {
        if (!target.exists()) return true
        val isLink = runCatching { (Os.lstat(target.absolutePath).st_mode and 0xF000) == 0xA000 }.getOrDefault(false)
        if (!isLink && target.isDirectory) {
            target.listFiles()?.forEach { deleteRecursivelySafe(it) }
        }
        return target.delete()
    }

    private fun isDangerousHostCommand(cmd: String): Boolean {
        val lower = cmd.lowercase()
        return DANGEROUS_HOST_PATTERNS.any { lower.contains(it) }
    }

    private fun stripAnsi(text: String): String = text.replace(ANSI_ESCAPE_REGEX, "")

    private fun shellSingleQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}
