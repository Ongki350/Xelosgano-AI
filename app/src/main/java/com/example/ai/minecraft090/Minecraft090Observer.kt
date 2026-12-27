package com.example.ai.minecraft090

import android.content.Context
import android.util.Log
import com.example.ai.BlockWorldGameHelper
import com.example.ai.minecraft.CustomBlueprintParser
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
Kamu mengontrol SteveAI di Minecraft PE 0.9.0 (protokol 16). Perintah: follow, jump, tower, wall, house, modern_house, destroy, build_custom, stop. State: pos, pemain, rumah.
Balas HANYA dengan SATU objek JSON valid (tanpa teks tambahan di luar JSON):
- {"action":"follow","player":"","reason":"mengikuti pemain terdekat"}
- {"action":"jump","reason":"melompat"}
- {"action":"tower","reason":"bangun menara cobblestone"}
- {"action":"wall","reason":"bangun dinding cobblestone"}
- {"action":"house","reason":"bangun rumah 4x4 lengkap"}
- {"action":"modern_house","reason":"bangun rumah modern putih minimalis Quartz 5x5"}
- {"action":"destroy","reason":"bongkar rumah / hancurkan blok"}
- {"action":"stop","reason":"diam"}
- {"action":"done","completed":true,"reason":"[DONE] tugas selesai"}

DAFTAR BLOK 0.9.0 (ID:meta):
- 1:0 Stone, 2:0 Grass, 3:0 Dirt, 4:0 Cobblestone, 5:0 Oak Planks, 5:1 Spruce, 5:2 Birch, 5:3 Jungle
- 12:0 Sand, 13:0 Gravel, 17:0 Oak Log, 18:0 Leaves, 20:0 Glass
- 24:0 Sandstone, 35:0 White Wool, 35:1 Orange, 35:2 Magenta, 35:3 Light Blue, 35:4 Yellow, 35:5 Lime, 35:6 Pink, 35:7 Gray, 35:8 Light Gray, 35:9 Cyan, 35:10 Purple, 35:11 Blue, 35:12 Brown, 35:13 Green, 35:14 Red, 35:15 Black
- 45:0 Brick, 49:0 Obsidian, 50:0 Torch, 85:0 Brick Fence, 89:0 Glowstone
- 98:0 Stone Brick, 98:1 Mossy, 98:2 Cracked, 98:3 Chiseled
- 155:0 Block of Quartz, 155:1 Chiseled Quartz, 155:2 Quartz Pillar
- 156:0 Quartz Stairs, 44:7 Quartz Slab
- 324:0 Wooden Door
JANGAN pakai concrete (251) atau terracotta (159) — tidak ada di 0.9.0.
Untuk rumah modern / minimalis / putih → gunakan Quartz (155:0/1/2) + Glass (20) + Stone Brick (98) + Torch (50) / Glowstone (89).
Format build_custom: {"dx":0,"dy":0,"dz":0,"item":155,"meta":0,"face":1}

${CustomBlueprintParser.describeForPrompt()}

Aturan:
1. Untuk rumah 4x4 biasa gunakan "house". Untuk rumah modern putih minimalis 5x5 gunakan "modern_house". Gunakan "build_custom" HANYA kalau user minta bangunan di luar preset (misalnya menara unik, patung, gazebo, jembatan, dinding pola, atau rumah putih custom dengan kaca lebar & atap datar).
2. Pilih aksi sesuai tugas user dan state SteveAI terbaru.
3. Jika tugas sudah selesai, kirim {"action":"done","completed":true,"reason":"[DONE] tugas selesai"}.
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
                        "modern_house", "modernhouse", "buildmodernhouse", "build_modern_house" -> {
                            SteveBot090.buildModernHouse()
                            val r = reason.ifBlank { "rumah modern putih minimalis" }
                            Minecraft090Repository.updateResponse(r)
                            Minecraft090Repository.addLog("AI 0.9.0 → modern_house: $r")
                        }
                        "destroy" -> SteveBot090.destroy()
                        "build_custom", "custom", "custom_build", "buildcustom" -> {
                            val bp = CustomBlueprintParser.parse(obj ?: JSONObject()) { warn ->
                                Minecraft090Repository.addLog(warn)
                            }
                            if (bp != null) {
                                SteveBot090.buildCustom(bp)
                                Minecraft090Repository.updateResponse("OK: custom build ${bp.name} (${bp.steps.size} blok)")
                                Minecraft090Repository.addLog("AI 0.9.0 → build_custom: ${bp.name}")
                            } else {
                                val warn = "build_custom JSON tidak valid atau > 200 langkah — fallback ke stop"
                                Minecraft090Repository.updateResponse(warn)
                                Minecraft090Repository.addLog(warn, isError = true)
                                SteveBot090.stop()
                            }
                        }
                        "stop" -> SteveBot090.stop()
                        "done" -> SteveBot090.stop()
                        else -> SteveBot090.stop()
                    }
                    if (action !in setOf(
                            "build_custom", "custom", "custom_build", "buildcustom",
                            "modern_house", "modernhouse", "buildmodernhouse", "build_modern_house"
                        )
                    ) {
                        Minecraft090Repository.updateResponse(reason.ifBlank { "OK: $action" })
                        Minecraft090Repository.addLog("AI 0.9.0 → $action: $reason")
                    }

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
