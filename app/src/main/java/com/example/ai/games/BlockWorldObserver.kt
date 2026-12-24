package com.example.ai.games

import android.content.Context
import android.util.Log
import com.example.ai.BlockWorldGameHelper
import com.example.ai.BlockWorldRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONObject

object BlockWorldObserver {
    private const val TAG = "BlockWorldObserver"

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        val appCtx = context.applicationContext
        appContext = appCtx
        BlockWorldSkillRepository.ensureLoaded(appCtx)
    }

    private val BLOCK_WORLD_SYSTEM_PROMPT = """
Kamu mengontrol karakter Steve di game Xelosgano Block World (dunia 64x64x32 dengan biome plains, forest, beach, mountain, river; desa; gua bawah tanah; zombie & villager).
Balas HANYA dengan SATU objek JSON valid (tanpa teks tambahan di luar JSON).
Aksi yang tersedia:
- {"action":"use_skill","skill_id":"mineWood","reason":"memakai skill yang sudah ada"}
- {"action":"move_to","pos":{"x":12,"y":64,"z":10},"reason":"mendekati pohon"}
- {"action":"mine_block","pos":{"x":11,"y":64,"z":10},"reason":"menambang kayu"}
- {"action":"place_block","block":"wood","pos":{"x":9,"y":64,"z":9},"reason":"pasang dinding rumah"}
- {"action":"craft","item":"wooden_pickaxe","reason":"buat alat"}
- {"action":"craft_at_table","item":"stone_pickaxe","reason":"craft 3x3 di crafting table"}
- {"action":"smelt","input":"iron_ore","fuel":"coal_ore","reason":"masak iron ore di furnace"}
- {"action":"eat","food":"auto","reason":"makan untuk memulihkan hunger"}
- {"action":"craft_armor","slot":"chestplate","material":"iron","reason":"buat & pakai armor"}
- {"action":"equip_armor","slot":"helmet","armor":"iron_helmet","reason":"pakai armor terbaik"}
- {"action":"enchant","item":"pickaxe","enchant":"Efficiency","level":1,"reason":"enchant alat di enchanting_table"}
- {"action":"trade","trade_index":0,"reason":"tukar item dengan villager"}
- {"action":"spawn_boss","reason":"munculkan boss Ender Dragon"}
- {"action":"fight_boss","reason":"lawan Ender Dragon (attack/dodge/heal otomatis)"}
- {"action":"place_redstone","block":"redstone_wire","reason":"taruh kabel redstone"}
- {"action":"activate_lever","reason":"toggle lever untuk aktifkan sirkuit redstone"}
- {"action":"build_piston_door","reason":"bangun sirkuit lever -> wire -> piston door"}
- {"action":"brew_potion","ingredient":"sugar","reason":"racik potion di brewing_stand"}
- {"action":"drink_potion","type":"healing","reason":"minum potion untuk efek/HP"}
- {"action":"fish","reason":"lempar pancing di dekat air"}
- {"action":"till_soil","reason":"ubah dirt/grass menjadi farmland pakai hoe"}
- {"action":"plant_seeds","crop":"wheat","reason":"tanam bibit di farmland"}
- {"action":"harvest_crops","reason":"panen tanaman yang sudah matang (tahap 4/4)"}
- {"action":"use_bone_meal","reason":"percepat pertumbuhan tanaman 1 tahap"}
- {"action":"attack","target":"zombie","reason":"serang zombie"}
- {"action":"wait","reason":"menunggu"}
- {"action":"done","completed":true,"reason":"tugas selesai"}

=== ATURAN SURVIVAL & ENDGAME (WAJIB) ===
- Jika hunger == 0 → WAJIB makan dulu (`eatFood` / `{"action":"eat"}`) sebelum menambang atau bertarung!
- Jika hunger < 10 → prioritaskan makan (`eatFood`) agar tidak melambat.
- Jika health < 6 → WAJIB minum potion healing (`drinkPotion`) atau makan hingga hunger > 15, dan pakai armor terbaik (`equipArmor`).
- Jika XP dan lapis lazuli cukup serta dekat enchanting_table → pertimbangkan `enchantItem`.
- Jika dekat villager dan butuh emerald/roti/iron_pickaxe → gunakan `tradeWithVillager`.
- Jika `BOSS AKTIF` → gunakan `fightBoss` (attack/dodge/heal) untuk mengalahkan Ender Dragon.
- Jika punya `fishing_rod` + dekat air → AI bisa `fishInWater` lalu `cookFish`.
- Jika punya seeds + farmland → AI bisa `plantSeeds`, `useBoneMeal`, lalu `harvestCrops` saat matang.
- Jika punya redstone → AI bisa `placeRedstone`, `activateLever`, atau `buildPistonDoor`.

=== SKILL LIBRARY ===
Kamu memiliki Skill Library berisi skill yang pernah berhasil.
Skill tersedia (gunakan use_skill jika cocok):
- mineWood: "Menambang kayu dari pohon terdekat"
- gatherStone: "Mengumpulkan batu"
- attackZombie: "Menyerang zombie terdekat"
- craftWoodenPickaxe: "Membuat pickaxe kayu"
- exploreVillage: "Pergi ke desa terdekat dan temui villager"
- mineIronOre: "Tambang iron ore di gua terdekat"
- buildHouseInPlains: "Bangun rumah di biome plains"
- eatFood: "Makan makanan dari inventory untuk memulihkan hunger"
- craftAtTable: "Craft resep 3x3 di crafting table terdekat"
- smeltIron: "Smelt iron_ore + coal menjadi iron_ingot di furnace"
- makeCraftingTable: "Buat crafting_table dari 4 wood"
- makeFurnace: "Buat furnace dari 8 stone"
- craftArmor: "Craft & pakai armor (leather/iron/diamond) di crafting_table"
- equipArmor: "Pakai armor terbaik dari inventory ke slot kosong"
- enchantItem: "Enchant pickaxe/sword/armor di enchanting_table memakai XP & lapis_lazuli"
- makeEnchantingTable: "Buat enchanting_table dari 4 obsidian + 2 diamond + 1 book"
- getXP: "Cek jumlah XP & level Steve saat ini"
- tradeWithVillager: "Berdagang item dengan villager terdekat"
- fightBoss: "Spawn & lawan boss Ender Dragon (attack, dodge, heal otomatis)"
- placeRedstone: "Taruh redstone_wire di dekat Steve"
- activateLever: "Toggle lever/button redstone terdekat"
- buildPistonDoor: "Bangun sirkuit piston door (lever -> wire -> piston)"
- brewPotion: "Racik potion di brewing_stand (water_bottle + bahan)"
- drinkPotion: "Minum potion (healing/speed/strength/regeneration/poison)"
- makeBrewingStand: "Craft brewing_stand lalu taruh dekat Steve"
- craftFishingRod: "Craft fishing_rod (3 stick + 2 string)"
- fishInWater: "Memancing di dekat air (5-15 detik)"
- cookFish: "Smelt raw_fish menjadi cooked_fish di furnace"
- craftHoe: "Craft hoe untuk mengolah tanah"
- tillSoil: "Ubah dirt/grass menjadi farmland pakai hoe"
- plantSeeds: "Tanam seeds (wheat/carrot/potato) di farmland"
- harvestCrops: "Panen tanaman yang sudah matang (tahap 4/4)"
- useBoneMeal: "Gunakan bone_meal untuk percepat pertumbuhan tanaman"

=== SKILL ZIP & FOLDER ===
- saveWorldToZip: "Simpan dunia ke ZIP" (args: "nama_backup\n---\n/sdcard/Xelosgano/block_world/nama_backup.zip")
- extractBlueprintZip: "Ekstrak blueprint dari ZIP" (args: "/path/ke/blueprint.zip")
- listBlueprintZips: "Lihat isi ZIP blueprint" (args: "")
- makeWorldFolder: "Buat folder di dunia block" (args: "nama_folder")
- deleteWorldFile: "Hapus file/folder di dunia block" (args: "nama_file\nconfirm")
Gunakan skill ZIP & Folder jika user minta 'simpan dunia', 'backup', 'ekstrak blueprint', 'buat folder', 'hapus file'.

Sebelum merencanakan langkah baru, cek apakah ada skill yang cocok:
- Jika ada, gunakan: {"action": "use_skill", "skill_id": "<id>", "args": "<opsional>"}
- Jika tidak ada, rencanakan langkah baru: {"action": "move_to", ...}
Setelah berhasil menyelesaikan task, pertimbangkan untuk menyimpan
action sequence sebagai skill baru (jika bisa di-generalize).
""".trimIndent()

    suspend fun analyzeState(stateJson: String, task: String = BlockWorldRepository.currentTask.value): String {
        val ctx = appContext
            ?: throw IllegalStateException("BlockWorldObserver belum diinisialisasi dengan Context.")
        return analyzeState(context = ctx, stateJson = stateJson, task = task)
    }

    suspend fun analyzeState(
        context: Context,
        stateJson: String,
        task: String,
        preferCloudAi: Boolean? = null,
        feedbackHint: String? = null
    ): String {
        init(context)
        val worldStateBlock = BlockWorldGameHelper.formatWorldStateForPrompt(stateJson)
        val effectiveTask = task.ifBlank { "jelajahi dunia dan kumpulkan kayu" }

        // Retrieve relevant reusable Voyager-style skills before planning
        val relevantSkills = BlockWorldSkillRepository.searchSkills(context, effectiveTask, limit = 7)
        val skillsSection = buildString {
            append("Skill tersedia (gunakan use_skill jika cocok):\n")
            append(BlockWorldSkillRepository.formatSkillsForPrompt(relevantSkills))
            append("\n\nJika task bisa diselesaikan dengan skill yang ada, gunakan:\n")
            append("{\"action\": \"use_skill\", \"skill_id\": \"${relevantSkills.firstOrNull()?.id ?: "mineWood"}\", \"args\": \"\"}\n")
            append("Jika tidak, rencanakan langkah baru: {\"action\": \"move_to\", ...}")
        }

        val feedbackSection = if (!feedbackHint.isNullOrBlank()) {
            "\n\nCatatan langkah sebelumnya: $feedbackHint"
        } else {
            ""
        }

        val userPrompt = """
Tugas dari user: $effectiveTask
$skillsSection$feedbackSection

$worldStateBlock

Tentukan 1 langkah aksi berikutnya untuk Steve dalam format JSON.
""".trimIndent()

        val rawResponse = BlockWorldGameHelper.generateDecisionWithAi(
            context = context,
            systemPrompt = BLOCK_WORLD_SYSTEM_PROMPT,
            userPrompt = userPrompt,
            preferCloudAi = preferCloudAi
        )
        return BlockWorldGameHelper.extractDecisionJson(rawResponse)
    }

    suspend fun runObserverLoop(
        context: Context,
        task: String,
        intervalMs: Long = 2000L,
        preferCloudAi: Boolean? = null
    ) = withContext(Dispatchers.IO) {
        init(context)
        BlockWorldRepository.setTask(task)
        BlockWorldRepository.setError(null)
        BlockWorldRepository.setAiRunning(true)

        val actionSequence = mutableListOf<String>()
        var feedbackHint: String? = null
        var skillSavedForTask = false

        try {
            while (currentCoroutineContext().isActive && BlockWorldRepository.isAiRunning.value) {
                val stateJson = BlockWorldRepository.currentState.value
                if (stateJson.isNotBlank()) {
                    try {
                        val decisionJson = analyzeState(
                            context = context,
                            stateJson = stateJson,
                            task = BlockWorldRepository.currentTask.value,
                            preferCloudAi = preferCloudAi,
                            feedbackHint = feedbackHint
                        )

                        val obj = try {
                            JSONObject(decisionJson)
                        } catch (_: Throwable) {
                            null
                        }
                        val action = obj?.optString("action", "wait")?.lowercase().orEmpty()

                        if (action == "use_skill") {
                            val skillId = obj?.optString("skill_id", "")?.trim().orEmpty()
                            val skillArgs = obj?.let {
                                val raw = it.opt("args")
                                when (raw) {
                                    is JSONObject -> raw.toString()
                                    null, JSONObject.NULL -> ""
                                    else -> raw.toString().trim()
                                }
                            }.orEmpty()
                            val skill = BlockWorldSkillRepository.findSkillById(context, skillId)
                            if (skill != null) {
                                val execResult = BlockWorldSkillExecutor.executeSkillDetailed(context, skill, skillArgs)
                                val logObj = JSONObject().apply {
                                    put("action", "use_skill")
                                    put("skill_id", skill.id)
                                    if (skillArgs.isNotBlank()) put("args", skillArgs)
                                    put(
                                        "reason",
                                        if (execResult.success && execResult.verified) {
                                            "OK: ${execResult.message}"
                                        } else {
                                            "Gagal: ${execResult.message} (replan)"
                                        }
                                    )
                                }
                                BlockWorldRepository.updateDecision(logObj.toString())
                                if (execResult.success && execResult.verified) {
                                    feedbackHint = "Skill '${skill.id}' berhasil: ${execResult.message}."
                                } else {
                                    feedbackHint = "Skill '${skill.id}' gagal (${execResult.message}). Rencanakan langkah baru tanpa mengulang skill itu."
                                }
                            } else {
                                feedbackHint = "Skill '$skillId' tidak ditemukan. Gunakan skill lain dari daftar atau rencanakan langkah baru."
                                BlockWorldRepository.updateDecision(
                                    JSONObject().apply {
                                        put("action", "wait")
                                        put("reason", "Skill '$skillId' tidak ditemukan — replanning")
                                    }.toString()
                                )
                            }
                        } else {
                            BlockWorldRepository.updateDecision(decisionJson)
                            BlockWorldRepository.setError(null)

                            if (action in setOf(
                                    "move_to", "mine_block", "place_block", "craft", "attack",
                                    "craft_armor", "equip_armor", "enchant", "trade", "fight_boss",
                                    "place_redstone", "activate_lever", "build_piston_door",
                                    "brew_potion", "drink_potion", "fish",
                                    "till_soil", "plant_seeds", "harvest_crops", "use_bone_meal"
                                )
                            ) {
                                actionSequence.add(decisionJson)
                                feedbackHint = null
                            }

                            if (BlockWorldGameHelper.isTaskCompleted(decisionJson)) {
                                if (!skillSavedForTask &&
                                    actionSequence.isNotEmpty() &&
                                    BlockWorldSkillRepository.isAutoSaveEnabled(context)
                                ) {
                                    saveLearnedSkill(context, BlockWorldRepository.currentTask.value, actionSequence)
                                    skillSavedForTask = true
                                }
                                BlockWorldRepository.setAiRunning(false)
                                break
                            }
                        }
                    } catch (t: Throwable) {
                        Log.w(TAG, "AI observer step error: ${t.message}", t)
                        BlockWorldRepository.setError(t.message ?: "Gagal memanggil AI")
                        if (t is IllegalStateException &&
                            (t.message?.contains("belum dimuat") == true || t.message?.contains("belum diatur") == true)
                        ) {
                            BlockWorldRepository.setAiRunning(false)
                            break
                        }
                    }
                }
                delay(intervalMs.coerceAtLeast(1000L))
            }
        } finally {
            // Auto-save partial successful sequence if user stops after >= 2 meaningful steps
            if (!skillSavedForTask &&
                actionSequence.size >= 2 &&
                BlockWorldSkillRepository.isAutoSaveEnabled(context)
            ) {
                try {
                    saveLearnedSkill(context, BlockWorldRepository.currentTask.value, actionSequence)
                } catch (t: Throwable) {
                    Log.w(TAG, "Gagal auto-save skill: ${t.message}")
                }
            }
            BlockWorldRepository.setAiRunning(false)
        }
    }

    private fun saveLearnedSkill(
        context: Context,
        task: String,
        actionSequence: List<String>
    ) {
        val cleanTask = task.trim().ifBlank { "autoSkill" }
        val skillId = BlockWorldSkillRepository.sanitizeSkillId(cleanTask)
        val skillCode = BlockWorldSkillRepository.generateSkillCode(actionSequence, skillId)
        val saved = BlockWorldSkillRepository.saveSkill(
            context = context,
            name = cleanTask.take(40),
            description = "Skill otomatis untuk tugas: ${cleanTask.take(90)} (${actionSequence.size} langkah)",
            code = skillCode,
            preferredId = skillId
        )
        Log.i(TAG, "Auto-saved learned skill '${saved.id}' (${actionSequence.size} steps)")
    }

    fun stopObserverLoop() {
        BlockWorldRepository.setAiRunning(false)
    }

    // =========================================================================
    // Godot Bridge Mode — Bidirectional HTTP AI Observer Loop
    // =========================================================================

    private val GODOT_BRIDGE_SYSTEM_PROMPT = """
Kamu mengontrol Steve di game Xelosgano Craft via Godot Bridge.
Balas HANYA dengan SATU objek JSON valid (tanpa teks tambahan di luar JSON).
Format JSON perintah:
- {"action":"move_to","pos":[10,64,20],"reason":"mendekati pohon"}
- {"action":"mine_block","pos":[11,64,20],"reason":"menambang kayu/batu"}
- {"action":"place_block","pos":[9,64,19],"args":{"block":"wood"},"reason":"pasang blok"}
- {"action":"craft","args":{"item":"wooden_pickaxe"},"reason":"membuat alat"}
- {"action":"attack","args":{"target":"zombie"},"reason":"serang musuh"}
- {"action":"eat","args":{"food":"auto"},"reason":"makan untuk pulihkan hunger"}
- {"action":"explore","reason":"menjelajahi area sekitar"}
- {"action":"wait","reason":"menunggu"}
- {"action":"done","completed":true,"reason":"[DONE] tugas selesai"}

Aturan:
1. Baca state terakhir dari Godot (posisi Steve, HP, hunger, inventory, world, entities).
2. Jika response sebelumnya gagal, jangan ulangi aksi identik — sesuaikan koordinat atau pilih aksi alternatif.
3. Jika tugas sudah selesai, kirim {"action":"done","completed":true,"reason":"[DONE] tugas selesai"}.
""".trimIndent()

    suspend fun analyzeGodotState(
        context: Context,
        godotState: GodotState?,
        task: String,
        lastResponseHint: String? = null,
        preferCloudAi: Boolean? = null
    ): String {
        init(context)
        val effectiveTask = task.trim().ifBlank { "jelajahi dunia dan kumpulkan kayu" }
        val stateText = if (godotState != null) {
            godotState.toCompactJsonString()
        } else {
            "{\"steve\":{},\"world\":{},\"entities\":[]}"
        }
        val hintSection = if (!lastResponseHint.isNullOrBlank()) {
            "\n\nBalasan Godot terakhir: $lastResponseHint"
        } else {
            ""
        }

        val userPrompt = """
Tugas dari user: $effectiveTask$hintSection

State Godot terbaru:
$stateText

Tentukan 1 perintah JSON berikutnya untuk dikirim ke Godot POST /command.
""".trimIndent()

        val rawResponse = BlockWorldGameHelper.generateDecisionWithAi(
            context = context,
            systemPrompt = GODOT_BRIDGE_SYSTEM_PROMPT,
            userPrompt = userPrompt,
            preferCloudAi = preferCloudAi
        )
        return BlockWorldGameHelper.extractDecisionJson(rawResponse)
    }

    suspend fun runGodotObserverLoop(
        context: Context,
        godotUrl: String,
        task: String,
        intervalMs: Long = 2000L,
        preferCloudAi: Boolean? = null
    ) = withContext(Dispatchers.IO) {
        init(context)
        val baseUrl = GodotBridgeClient.normalizeBaseUrl(godotUrl)
        GodotBridgeRepository.setServerUrl(baseUrl)
        GodotBridgeRepository.setCurrentTask(task)
        GodotBridgeRepository.setError(null)
        GodotBridgeRepository.setObserverRunning(true)
        GodotBridgeRepository.addSystemLog("AI Observer Godot dimulai", "Target: $baseUrl • Tugas: $task")

        try {
            while (currentCoroutineContext().isActive && GodotBridgeRepository.isObserverRunning.value) {
                try {
                    // 1. Read latest state from Godot (/state) or fallback to last GodotResponse.state
                    val fetchedState = GodotBridgeClient.fetchState(baseUrl)
                    val activeState = if (fetchedState != null) {
                        GodotBridgeRepository.updateState(fetchedState)
                        GodotBridgeRepository.setConnected(true)
                        fetchedState
                    } else {
                        GodotBridgeRepository.getLastResponse()?.state
                            ?: GodotBridgeRepository.getLastState()
                    }

                    val lastResp = GodotBridgeRepository.getLastResponse()
                    val lastHint = lastResp?.let {
                        "success=${it.success}, message=${it.message}"
                    }

                    // 2. Ask AI Observer to plan next step
                    val decisionJson = analyzeGodotState(
                        context = context,
                        godotState = activeState,
                        task = GodotBridgeRepository.currentTask.value,
                        lastResponseHint = lastHint,
                        preferCloudAi = preferCloudAi
                    )

                    // Check for [DONE] marker in raw decision or parsed JSON
                    val doneMarker = decisionJson.contains("[DONE]", ignoreCase = true) ||
                        BlockWorldGameHelper.isTaskCompleted(decisionJson)

                    // 3. Parse into GodotCommand and send via POST /command
                    val command = GodotBridgeClient.parseCommandFromDecisionJson(decisionJson)
                        ?: GodotCommand(
                            action = if (doneMarker) "done" else "wait",
                            reason = decisionJson.take(120)
                        )

                    GodotBridgeRepository.updateCommand(command)
                    val response = GodotBridgeClient.sendCommand(baseUrl, command)
                    GodotBridgeRepository.updateResponse(response)
                    GodotBridgeRepository.setConnected(response.httpCode in 200..399 || response.success)

                    if (doneMarker) {
                        GodotBridgeRepository.addSystemLog("Tugas selesai ([DONE]) — Observer berhenti")
                        break
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "Godot observer error: ${t.message}", t)
                    val msg = t.message ?: "Gagal menjalankan langkah AI Observer Godot"
                    GodotBridgeRepository.setError(msg)
                    GodotBridgeRepository.addSystemLog("Error Observer: $msg", isError = true)
                    if (t is IllegalStateException &&
                        (msg.contains("belum dimuat") || msg.contains("belum diatur"))
                    ) {
                        break
                    }
                }
                delay(intervalMs.coerceAtLeast(1000L))
            }
        } finally {
            GodotBridgeRepository.setObserverRunning(false)
            GodotBridgeRepository.addSystemLog("AI Observer Godot berhenti")
        }
    }

    fun stopGodotObserverLoop() {
        GodotBridgeRepository.setObserverRunning(false)
    }
}
