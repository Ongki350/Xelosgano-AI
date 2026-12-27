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
Kamu mengontrol SteveAI di Minecraft PE 0.6.1. State: pos, pemain, bangunan. Perintah: follow, jump, tower, wall, house, modern_house, bridge, farm, mine, goto, clear, cancel_all, destroy, build_custom, stop.
Balas HANYA dengan SATU objek JSON valid (tanpa teks tambahan di luar JSON):
- {"action":"follow","player":"","reason":"mengikuti pemain terdekat"}
- {"action":"jump","reason":"melompat"}
- {"action":"tower","reason":"bangun menara cobblestone"}
- {"action":"wall","reason":"bangun dinding cobblestone"}
- {"action":"house","reason":"bangun rumah lengkap"}
- {"action":"modern_house","reason":"bangun rumah modern 2 lantai"}
- {"action":"bridge","panjang":10,"lebar":2,"reason":"membuat jembatan"}
- {"action":"farm","ukuran":5,"reason":"membuat petak kebun"}
- {"action":"mine","radius":3,"reason":"menambang area sekitar"}
- {"action":"goto","x":0,"y":64,"z":0,"reason":"berjalan ke koordinat"}
- {"action":"clear","radius":2,"reason":"membersihkan area"}
- {"action":"cancel_all","reason":"batalkan semua antrean"}
- {"action":"destroy","reason":"hancurkan blok bangunan"}
- {"action":"stop","reason":"diam"}
- {"action":"done","completed":true,"reason":"[DONE] tugas selesai"}

${CustomBlueprintParser.describeForPrompt()}

Aturan:
1. Gunakan build_custom HANYA kalau user minta bangunan di luar preset (rumah/modern_house/tower/wall/bridge/farm/mine/clear). Kalau user minta preset, pakai action preset tersebut.
2. Pilih aksi sesuai tugas user dan state SteveAI terbaru.
3. Jika tugas sudah selesai, kirim {"action":"done","completed":true,"reason":"[DONE] tugas selesai"}.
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
                        "modern_house", "buildmodernhouse", "build_modern_house", "modernhouse" -> SteveBot.buildModernHouse()
                        "bridge", "buildbridge", "build_bridge" -> SteveBot.buildBridge(
                            obj?.optInt("panjang", 10) ?: 10,
                            obj?.optInt("lebar", 2) ?: 2
                        )
                        "farm", "buildfarm", "build_farm" -> SteveBot.buildFarm(
                            obj?.optInt("ukuran", 5) ?: 5
                        )
                        "mine" -> SteveBot.mine(
                            obj?.optInt("radius", 3) ?: 3
                        )
                        "goto" -> SteveBot.goto(
                            obj?.optDouble("x", state.x.toDouble())?.toFloat() ?: state.x,
                            obj?.optDouble("y", state.y.toDouble())?.toFloat() ?: state.y,
                            obj?.optDouble("z", state.z.toDouble())?.toFloat() ?: state.z
                        )
                        "clear" -> SteveBot.clearArea(
                            obj?.optInt("radius", 2) ?: 2
                        )
                        "cancel_all" -> SteveBot.cancelAll()
                        "destroy" -> SteveBot.destroy()
                        "build_custom", "custom", "custom_build", "buildcustom" -> {
                            val bp = CustomBlueprintParser.parse(obj ?: JSONObject()) { warn ->
                                MinecraftBridgeRepository.addLog(warn)
                            }
                            if (bp != null) {
                                SteveBot.buildCustom(bp)
                                MinecraftBridgeRepository.updateResponse("OK: custom build ${bp.name} (${bp.steps.size} blok)")
                                MinecraftBridgeRepository.addLog("AI → build_custom: ${bp.name} (${bp.steps.size} blok)")
                            } else {
                                val warn = "build_custom JSON tidak valid atau > 200 langkah — fallback ke stop"
                                MinecraftBridgeRepository.updateResponse(warn)
                                MinecraftBridgeRepository.addLog(warn, isError = true)
                                SteveBot.stop()
                            }
                        }
                        "stop" -> SteveBot.stop()
                        "done" -> SteveBot.stop()
                        else -> SteveBot.stop()
                    }
                    if (action !in setOf("build_custom", "custom", "custom_build", "buildcustom")) {
                        MinecraftBridgeRepository.updateResponse(reason.ifBlank { "OK: $action" })
                        MinecraftBridgeRepository.addLog("AI → $action: $reason")
                    }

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
