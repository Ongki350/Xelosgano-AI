package com.example.ai.linux

/**
 * Mode eksekusi Linux sandbox untuk AI Agent.
 */
enum class LinuxMode(val id: String, val label: String, val shortLabel: String) {
    AUTO("auto", "Otomatis (Root → PRoot)", "Auto"),
    PROOT_NON_ROOT("proot", "Non-Root (PRoot)", "PRoot"),
    ROOT_CHROOT("root", "Root (Chroot)", "Root");

    companion object {
        fun fromId(id: String?): LinuxMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: AUTO
    }
}

/**
 * Engine aktual yang terpilih saat perintah dijalankan.
 */
enum class LinuxEngine(val displayName: String) {
    NONE("Belum Siap"),
    ROOT_CHROOT("Root Chroot"),
    PROOT_NON_ROOT("PRoot Non-Root")
}

/**
 * Pilihan distribusi rootfs yang didukung (untuk preset URL / panduan / metadata).
 */
enum class LinuxDistro(
    val id: String,
    val displayName: String,
    val defaultShell: String,
    val pkgManagerHint: String
) {
    ALPINE("alpine", "Alpine Linux", "/bin/sh", "apk add"),
    DEBIAN("debian", "Debian", "/bin/bash", "apt-get install -y"),
    UBUNTU("ubuntu", "Ubuntu", "/bin/bash", "apt-get install -y"),
    CUSTOM("custom", "Custom Rootfs", "/bin/sh", "auto")
}

/**
 * Informasi kesiapan binary native (`jniLibs`), akses root, dan rootfs di perangkat.
 */
data class LinuxRuntimeInfo(
    val abi: String = "unknown",
    val nativeLibDir: String = "",
    val hasProotBinary: Boolean = false,
    val prootPath: String = "",
    val hasProotLoader: Boolean = false,
    val prootLoaderPath: String = "",
    val hasProotLoader32: Boolean = false,
    val prootLoader32Path: String = "",
    val hasTallocLib: Boolean = false,
    val tallocPath: String = "",
    val isRootAvailable: Boolean = false,
    val rootfsDir: String = "",
    val rootfsInstalled: Boolean = false,
    val rootfsShellPath: String = "",
    val rootfsDistroName: String = "",
    val rootfsSizeBytes: Long = 0L,
    val hasDnsConfig: Boolean = false,
    val prootVersionOutput: String = ""
) {
    val isProotReady: Boolean
        get() = hasProotBinary && hasProotLoader && rootfsInstalled

    val isRootChrootReady: Boolean
        get() = isRootAvailable && rootfsInstalled

    fun resolveEngine(preferred: LinuxMode): LinuxEngine = when (preferred) {
        LinuxMode.ROOT_CHROOT -> if (isRootChrootReady) LinuxEngine.ROOT_CHROOT else LinuxEngine.NONE
        LinuxMode.PROOT_NON_ROOT -> if (isProotReady) LinuxEngine.PROOT_NON_ROOT else LinuxEngine.NONE
        LinuxMode.AUTO -> when {
            isRootChrootReady -> LinuxEngine.ROOT_CHROOT
            isProotReady -> LinuxEngine.PROOT_NON_ROOT
            else -> LinuxEngine.NONE
        }
    }

    fun missingRequirements(preferred: LinuxMode): List<String> {
        val missing = mutableListOf<String>()
        if (!rootfsInstalled) {
            missing.add("Rootfs Linux belum diimpor (contoh: Alpine minirootfs .tar.gz)")
        }
        when (preferred) {
            LinuxMode.PROOT_NON_ROOT -> {
                if (!hasProotBinary) missing.add("libproot.so belum ada di jniLibs/$abi/")
                if (!hasProotLoader) missing.add("libproot-loader.so belum ada di jniLibs/$abi/")
            }
            LinuxMode.ROOT_CHROOT -> {
                if (!isRootAvailable) missing.add("Akses root (su) tidak tersedia di perangkat")
            }
            LinuxMode.AUTO -> {
                if (!isRootAvailable && !hasProotBinary) {
                    missing.add("Perangkat non-root membutuhkan libproot.so di jniLibs/$abi/")
                }
                if (!isRootAvailable && !hasProotLoader) {
                    missing.add("Perangkat non-root membutuhkan libproot-loader.so di jniLibs/$abi/")
                }
            }
        }
        return missing
    }

    fun toPromptSummary(preferred: LinuxMode): String {
        val engine = resolveEngine(preferred)
        return buildString {
            appendLine("ABI: $abi")
            appendLine("Mode pilihan: ${preferred.label}")
            appendLine("Engine aktif: ${engine.displayName}")
            appendLine("Root (su): ${if (isRootAvailable) "tersedia" else "tidak tersedia"}")
            appendLine("PRoot binary: ${if (hasProotBinary) "ada" else "belum ada"}")
            appendLine("PRoot loader: ${if (hasProotLoader) "ada" else "belum ada"}")
            appendLine("Rootfs: ${if (rootfsInstalled) "$rootfsDistroName ($rootfsShellPath)" else "belum terpasang"}")
            if (missingRequirements(preferred).isNotEmpty()) {
                append("Kekurangan: ${missingRequirements(preferred).joinToString("; ")}")
            }
        }.trim()
    }
}

/**
 * Hasil eksekusi perintah Linux (PRoot atau Root Chroot).
 */
data class LinuxExecResult(
    val command: String,
    val stdout: String,
    val stderr: String,
    val exitCode: Int,
    val engineUsed: LinuxEngine,
    val durationMs: Long,
    val workingDir: String,
    val timedOut: Boolean = false
) {
    val isSuccess: Boolean get() = exitCode == 0 && !timedOut

    fun combinedOutput(): String {
        val cleanOut = stdout.trimEnd()
        val cleanErr = stderr.trimEnd()
        return when {
            cleanOut.isNotBlank() && cleanErr.isNotBlank() -> "$cleanOut\n[stderr]\n$cleanErr"
            cleanOut.isNotBlank() -> cleanOut
            cleanErr.isNotBlank() -> cleanErr
            timedOut -> "Timeout: proses melebihi batas waktu."
            exitCode == 0 -> "(Perintah selesai tanpa output, exit code 0)"
            else -> "(Selesai dengan exit code $exitCode)"
        }
    }
}

/**
 * Satu entri log terminal/aktivitas Linux.
 */
data class LinuxLogEntry(
    val timestampMs: Long = System.currentTimeMillis(),
    val text: String,
    val isError: Boolean = false,
    val isCommand: Boolean = false,
    val exitCode: Int? = null,
    val durationMs: Long? = null
)

/**
 * Progress impor/ekstrak archive rootfs `.tar.gz` atau `.tar`.
 */
data class RootfsInstallProgress(
    val isRunning: Boolean = false,
    val extractedEntries: Int = 0,
    val currentFile: String = "",
    val statusText: String = ""
)
