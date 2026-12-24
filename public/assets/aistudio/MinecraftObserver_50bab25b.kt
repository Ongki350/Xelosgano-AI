package com.example.ai.minecraft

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
 * Autonomous AI Observer loop for Minecraft PE 0.6.1 Bridge (2-second interval).
 * Reads SteveAI state -> asks AI to plan next action -> enqueues command to SteveBot -> repeats until [DONE].
 */
object MinecraftObserver {
    private const val TAG = "MinecraftObserver"

    private val SYSTEM_PROMPT = """
Kamu mengontrol SteveAI di Minecraft PE 0.6.1. State: pos, pemain, bangunan. Perintah: follow, jump, tower, wall, house, destroy, stop.
Balas HANYA dengan SATU objek JSON valid (tanpa teks tambahan di luar JSON):
- {"action":"follow","player":"","reason":"mengikuti pemain terdekat"}
- {"action":"jump","reason":"melompat"}
- {"action":"tower","reason":"bangun menara cobblestone"}
- {"action":"wall","reason":"bangun dinding cobblestone"}
- {"action":"house","reason":"bangun rumah lengkap"}
- {"action":"destroy","reason":"hancurkan blok bangunan"}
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
        val effectiveTask = task.trim().ifBlank { "ikuti pemain terdekat lalu lompat" }
        MinecraftBridgeRepository.setCurrentTask(effectiveTask)
        MinecraftBridgeRepository.setError(null)
        MinecraftBridgeRepository.setObserverRunning(true)
        MinecraftBridgeRepository.addLog("AI Observer dimulai — Tugas: $effectiveTask")

        try {
            while (currentCoroutineContext().isActive && MinecraftBridgeRepository.isObserverRunning.value) {
                // tunggu rumah selesai, supaya AI tidak memotong pekerjaan
                if (SteveBot.isBuilding()) {
                    delay(intervalMs.coerceAtLeast(1000L))
                    continue
                }
                try {
                    val state = SteveBot.getState()
                    val lastCmd = MinecraftBridgeRepository.lastCommand
                    val lastResp = MinecraftBridgeRepository.lastResponse
                    val userPrompt = buildString {
                        appendLine("Tugas user: $effectiveTask")
                        appendLine()
                        appendLine("State SteveAI:")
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

                    MinecraftBridgeRepository.updateCommand("AI: $action${if (playerArg.isNotBlank()) " ($playerArg)" else ""}")
                    when (action) {
                        "follow" -> SteveBot.follow(playerArg.ifBlank { state.targetPlayer })
                        "jump" -> SteveBot.jump()
                        "tower", "buildtower", "build_tower" -> SteveBot.buildTower()
                        "wall", "buildwall", "build_wall" -> SteveBot.buildWall()
                        "house", "buildhouse", "build_house" -> SteveBot.buildHouse()
                        "destroy" -> SteveBot.destroy()
                        "stop" -> SteveBot.stop()
                        "done" -> SteveBot.stop()
                        else -> SteveBot.stop()
                    }
                    MinecraftBridgeRepository.updateResponse(reason.ifBlank { "OK: $action" })
                    MinecraftBridgeRepository.addLog("AI → $action: $reason")

                    if (doneMarker || action == "done") {
                        MinecraftBridgeRepository.addLog("AI Observer selesai ([DONE])")
                        break
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "MinecraftObserver step error: ${t.message}", t)
                    val msg = t.message ?: "Gagal menjalankan langkah AI Observer"
                    MinecraftBridgeRepository.setError(msg)
                    MinecraftBridgeRepository.addLog("Error AI Observer: $msg", isError = true)
                    if (t is IllegalStateException &&
                        (msg.contains("belum dimuat") || msg.contains("belum diatur"))
                    ) {
                        break
                    }
                }
                delay(intervalMs.coerceAtLeast(1000L))
            }
        } finally {
            MinecraftBridgeRepository.setObserverRunning(false)
            MinecraftBridgeRepository.addLog("AI Observer berhenti")
        }
    }

    fun stopObserverLoop() {
        MinecraftBridgeRepository.setObserverRunning(false)
    }
}
