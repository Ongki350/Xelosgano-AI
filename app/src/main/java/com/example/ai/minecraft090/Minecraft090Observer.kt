package com.example.ai.minecraft090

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
 * Autonomous AI Observer loop (2-second interval) for Minecraft PE 0.9.0 Bridge (protocol 16).
 */
object Minecraft090Observer {
    private const val TAG = "Minecraft090Observer"

    private val SYSTEM_PROMPT = """
Kamu mengontrol SteveAI di Minecraft PE 0.9.0 (protokol 16). Perintah: follow, jump, tower, wall, house, destroy, stop. State: pos, pemain, rumah.
Balas HANYA dengan SATU objek JSON valid (tanpa teks tambahan di luar JSON):
- {"action":"follow","player":"","reason":"mengikuti pemain terdekat"}
- {"action":"jump","reason":"melompat"}
- {"action":"tower","reason":"bangun menara cobblestone"}
- {"action":"wall","reason":"bangun dinding cobblestone"}
- {"action":"house","reason":"bangun rumah 4x4 lengkap"}
- {"action":"destroy","reason":"bongkar rumah / hancurkan blok"}
- {"action":"stop","reason":"diam"}
- {"action":"done","completed":true,"reason":"[DONE] tugas selesai"}

Aturan:
1. Pilih aksi sesuai tugas user dan state SteveAI terbaru.
2. Jika tugas sudah selesai, kirim {"action":"done","completed":true,"reason":"[DONE] tugas selesai"}.
""".trimIndent()

    suspend fun runObserverLoop(
        context: Context,
        task: String,
        intervalMs: Long = 2000L,
        preferCloudAi: Boolean? = null
    ) = withContext(Dispatchers.IO) {
        val effectiveTask = task.trim().ifBlank { "bangun rumah di dekat pemain" }
        Minecraft090Repository.setCurrentTask(effectiveTask)
        Minecraft090Repository.setError(null)
        Minecraft090Repository.setObserverRunning(true)
        Minecraft090Repository.addLog("AI Observer 0.9.0 dimulai — Tugas: $effectiveTask")

        try {
            while (currentCoroutineContext().isActive && Minecraft090Repository.isObserverRunning.value) {
                if (SteveBot090.isBuilding()) {
                    delay(intervalMs.coerceAtLeast(1000L))
                    continue
                }
                try {
                    val state = SteveBot090.getState()
                    val lastCmd = Minecraft090Repository.lastCommand
                    val lastResp = Minecraft090Repository.lastResponse
                    val userPrompt = buildString {
                        appendLine("Tugas user: $effectiveTask")
                        appendLine()
                        appendLine("State SteveAI 0.9.0:")
                        appendLine(state.toPromptSummary())
                        if (lastCmd.isNotBlank()) {
                            appendLine()
                            appendLine("Perintah terakhir: $lastCmd | Respon: $lastResp")
                        }
                        appendLine()
                        append("Tentukan 1 perintah JSON berikutnya untuk SteveAI.")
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
                    val action = obj?.optString("action", "stop")?.trim()?.lowercase().orEmpty()
                    val playerArg = obj?.optString("player", "")?.trim().orEmpty()
                    val reason = obj?.optString("reason", decisionJson.take(100))?.trim().orEmpty()

                    Minecraft090Repository.updateCommand("AI: $action${if (playerArg.isNotBlank()) " ($playerArg)" else ""}")
                    when (action) {
                        "follow" -> SteveBot090.follow(playerArg.ifBlank { state.targetPlayer })
                        "jump" -> SteveBot090.jump()
                        "tower", "buildtower", "build_tower" -> SteveBot090.tower()
                        "wall", "buildwall", "build_wall" -> SteveBot090.wall()
                        "house", "buildhouse", "build_house" -> SteveBot090.house()
                        "destroy" -> SteveBot090.destroy()
                        "stop" -> SteveBot090.stop()
                        "done" -> SteveBot090.stop()
                        else -> SteveBot090.stop()
                    }
                    Minecraft090Repository.updateResponse(reason.ifBlank { "OK: $action" })
                    Minecraft090Repository.addLog("AI 0.9.0 → $action: $reason")

                    if (doneMarker || action == "done") {
                        Minecraft090Repository.addLog("AI Observer 0.9.0 selesai ([DONE])")
                        break
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "Minecraft090Observer step error: ${t.message}", t)
                    val msg = t.message ?: "Gagal menjalankan langkah AI Observer 0.9.0"
                    Minecraft090Repository.setError(msg)
                    Minecraft090Repository.addLog("Error AI Observer 0.9.0: $msg", isError = true)
                    if (t is IllegalStateException &&
                        (msg.contains("belum dimuat") || msg.contains("belum diatur"))
                    ) {
                        break
                    }
                }
                delay(intervalMs.coerceAtLeast(1000L))
            }
        } finally {
            Minecraft090Repository.setObserverRunning(false)
            Minecraft090Repository.addLog("AI Observer 0.9.0 berhenti")
        }
    }

    fun stopObserverLoop() {
        Minecraft090Repository.setObserverRunning(false)
    }
}
