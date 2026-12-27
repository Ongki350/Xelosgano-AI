package com.example.ai.linux

import android.content.Context
import android.util.Log
import com.example.ai.BlockWorldGameHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Loop AI Agent otonom untuk menjalankan tugas di dalam Linux Sandbox
 * (mendukung mode Root Chroot maupun Non-Root PRoot).
 * Mengikuti pola `Minecraft090Observer` agar tidak menyentuh file inti AI.
 */
object LinuxObserver {
    private const val TAG = "LinuxObserver"
    private const val MAX_STEPS = 12

    private val SYSTEM_PROMPT = """
Kamu adalah AI Agent dengan akses ke sandbox Linux (mendukung Root Chroot dan Non-Root PRoot).
Kamu berada di Alpine Linux (musl libc, BusyBox). Package manager: apk di /sbin/apk.
PATH selalu berisi /usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin.

Balas HANYA dengan SATU objek JSON valid (tanpa teks tambahan di luar JSON):
- {"action":"exec","command":"uname -a && ls -la","reason":"cek info sistem"}
- {"action":"run_script","script":"#!/bin/sh\necho halo","reason":"jalankan skrip multi-baris"}
- {"action":"read_file","path":"/root/file.txt","reason":"baca isi file di dalam Linux"}
- {"action":"write_file","path":"/root/hello.py","content":"print('hi')","reason":"tulis file di dalam Linux"}
- {"action":"install_pkg","package":"python3","reason":"pasang paket via apk add --no-cache"}
- {"action":"status","reason":"cek kesiapan binary proot/root/rootfs"}
- {"action":"done","completed":true,"reason":"[DONE] ringkasan hasil tugas"}

Aturan:
1. Untuk install package, langsung jalankan: apk add --no-cache <pkg> — JANGAN pakai command -v apk check.
2. Contoh: apk add --no-cache python3; lalu python3 --version.
3. Jangan pakai apt-get/pacman — itu untuk distro lain.
4. Untuk compile C: install gcc musl-dev lalu gcc main.c -o hello && ./hello.
5. Lakukan langkah bertahap dan periksa output langkah sebelumnya sebelum menentukan langkah berikutnya.
6. Jika Linux belum siap (libproot.so / loader / rootfs belum ada), segera laporkan dengan action "done" dan jelaskan apa yang kurang.
7. Jangan menjalankan perintah berbahaya terhadap perangkat host.
8. Ketika tugas pengguna selesai, kirim {"action":"done","completed":true,"reason":"[DONE] ..."}.
""".trimIndent()

    suspend fun runAgentLoop(
        context: Context,
        task: String,
        preferredMode: LinuxMode = LinuxEnvironmentRepository.selectedMode.value,
        intervalMs: Long = 1500L,
        preferCloudAi: Boolean? = null
    ) = withContext(Dispatchers.IO) {
        val effectiveTask = task.trim().ifBlank { "cek versi OS Linux, arsitektur CPU, dan ruang disk" }
        LinuxEnvironmentRepository.setCurrentTask(effectiveTask)
        LinuxEnvironmentRepository.setError(null)
        LinuxEnvironmentRepository.setObserverRunning(true)
        LinuxEnvironmentRepository.addLog("AI Agent Linux dimulai — Tugas: $effectiveTask")

        val history = mutableListOf<String>()
        try {
            var step = 0
            while (currentCoroutineContext().isActive &&
                LinuxEnvironmentRepository.isObserverRunning.value &&
                step < MAX_STEPS
            ) {
                step++
                try {
                    val info = LinuxBridge.inspectEnvironment(context)
                    val userPrompt = buildString {
                        appendLine("Tugas user: $effectiveTask")
                        appendLine("Langkah: $step / $MAX_STEPS")
                        appendLine()
                        appendLine("Status Linux Sandbox:")
                        appendLine(info.toPromptSummary(preferredMode))
                        if (history.isNotEmpty()) {
                            appendLine()
                            appendLine("Riwayat langkah terakhir:")
                            history.takeLast(5).forEach { appendLine(it) }
                        }
                        appendLine()
                        append("Tentukan 1 aksi JSON berikutnya.")
                    }

                    val rawAi = BlockWorldGameHelper.generateDecisionWithAi(
                        context = context,
                        systemPrompt = SYSTEM_PROMPT,
                        userPrompt = userPrompt,
                        preferCloudAi = preferCloudAi
                    )
                    val decisionJson = BlockWorldGameHelper.extractDecisionJson(rawAi)
                    val doneMarker = rawAi.contains("[DONE]", ignoreCase = true) ||
                        decisionJson.contains("[DONE]", ignoreCase = true) ||
                        BlockWorldGameHelper.isTaskCompleted(decisionJson)

                    val obj = runCatching { JSONObject(decisionJson) }.getOrNull()
                    val action = obj?.optString("action", "status")?.trim()?.lowercase().orEmpty()
                    val reason = obj?.optString("reason", decisionJson.take(120))?.trim().orEmpty()

                    LinuxEnvironmentRepository.addLog("AI [Langkah $step] → $action: $reason")

                    val observation = when (action) {
                        "exec" -> {
                            val cmd = obj?.optString("command", "").orEmpty().trim()
                            val res = LinuxBridge.executeCommand(context, cmd, preferredMode)
                            "exec '$cmd' (exit=${res.exitCode}, ${res.engineUsed.displayName}): ${res.combinedOutput().take(1200)}"
                        }
                        "run_script" -> {
                            val script = obj?.optString("script", "").orEmpty()
                            val res = LinuxBridge.executeScript(context, script, preferredMode)
                            "run_script (exit=${res.exitCode}): ${res.combinedOutput().take(1200)}"
                        }
                        "read_file" -> {
                            val path = obj?.optString("path", "").orEmpty().trim()
                            val res = LinuxBridge.readGuestFile(context, path)
                            res.fold(
                                onSuccess = { "read_file '$path': ${it.take(1200)}" },
                                onFailure = { "read_file '$path' ERROR: ${it.message}" }
                            )
                        }
                        "write_file" -> {
                            val path = obj?.optString("path", "").orEmpty().trim()
                            val content = obj?.optString("content", "").orEmpty()
                            val res = LinuxBridge.writeGuestFile(context, path, content)
                            res.fold(
                                onSuccess = { it },
                                onFailure = { "write_file '$path' ERROR: ${it.message}" }
                            )
                        }
                        "install_pkg" -> {
                            val pkg = obj?.optString("package", "").orEmpty().trim()
                            val res = LinuxBridge.installPackage(context, pkg, preferredMode)
                            "install_pkg '$pkg' (exit=${res.exitCode}): ${res.combinedOutput().take(1200)}"
                        }
                        "status" -> info.toPromptSummary(preferredMode)
                        "done" -> reason
                        else -> "Aksi tidak dikenal: $action"
                    }

                    history.add("[$step] $action -> $observation")

                    if (action != "exec" && action != "run_script" && action != "install_pkg" && action != "done") {
                        LinuxEnvironmentRepository.addLog(observation)
                    }

                    if (doneMarker || action == "done") {
                        LinuxEnvironmentRepository.addLog("AI Agent Linux selesai: $reason")
                        break
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "LinuxObserver step error: ${t.message}", t)
                    val msg = t.message ?: "Gagal menjalankan langkah AI Agent Linux"
                    LinuxEnvironmentRepository.setError(msg)
                    LinuxEnvironmentRepository.addLog("Error AI Agent Linux: $msg", isError = true)
                    if (t is IllegalStateException &&
                        (msg.contains("belum dimuat") || msg.contains("belum diatur"))
                    ) {
                        break
                    }
                }
                delay(intervalMs.coerceAtLeast(1000L))
            }
            if (step >= MAX_STEPS && LinuxEnvironmentRepository.isObserverRunning.value) {
                LinuxEnvironmentRepository.addLog("AI Agent Linux mencapai batas $MAX_STEPS langkah.")
            }
        } finally {
            LinuxEnvironmentRepository.setObserverRunning(false)
            LinuxEnvironmentRepository.addLog("AI Agent Linux berhenti")
        }
    }

    fun stopAgentLoop() {
        LinuxEnvironmentRepository.setObserverRunning(false)
        LinuxBridge.cancelRunningProcess()
    }
}
