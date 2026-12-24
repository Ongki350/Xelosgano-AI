package com.example.ai.games

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.math.sqrt

data class Skill(
    val id: String,
    val name: String,
    val description: String,
    val code: String,
    val embedding: List<Float> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val successCount: Int = 0,
    val failureCount: Int = 0
)

object BlockWorldSkillRepository {
    private const val TAG = "BlockWorldSkillRepo"
    private const val EXTERNAL_SKILLS_PATH = "/sdcard/Xelosgano/skills/block_world/skills.json"
    private const val INTERNAL_SKILLS_REL_PATH = "skills/block_world/skills.json"
    private const val PREF_NAME = "block_world_skill_prefs"
    private const val KEY_AUTO_SAVE = "auto_save_skill"
    private const val KEY_STARTER_V2_MERGED = "starter_v2_merged"
    private const val KEY_STARTER_V3_MIGRATED = "starter_v3_migrated"
    private const val KEY_STARTER_V4_MERGED = "starter_v4_merged"
    private const val KEY_STARTER_V5_MERGED = "starter_v5_merged"
    private const val KEY_STARTER_V6_MERGED = "starter_v6_merged"
    private const val KEY_STARTER_V7_MERGED = "starter_v7_merged"

    val ZIP_SKILL_IDS: Set<String> = setOf(
        "saveWorldToZip",
        "extractBlueprintZip",
        "listBlueprintZips",
        "makeWorldFolder",
        "deleteWorldFile"
    )

    fun isZipSkill(idOrName: String): Boolean {
        val normalized = idOrName.trim().lowercase(Locale.ROOT)
        return ZIP_SKILL_IDS.any { it.lowercase(Locale.ROOT) == normalized }
    }

    private val lock = Any()

    private val _skillsFlow = MutableStateFlow<List<Skill>>(emptyList())
    val skillsFlow: StateFlow<List<Skill>> = _skillsFlow.asStateFlow()

    private val _autoSaveFlow = MutableStateFlow(true)
    val autoSaveFlow: StateFlow<Boolean> = _autoSaveFlow.asStateFlow()

    private var initialized = false

    fun ensureLoaded(context: Context) {
        synchronized(lock) {
            if (!initialized) {
                val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                _autoSaveFlow.value = prefs.getBoolean(KEY_AUTO_SAVE, true)
                val loaded = mergeNewStarterSkillsIfNeededLocked(context, loadSkillsLocked(context), prefs)
                _skillsFlow.value = loaded
                initialized = true
            }
        }
    }

    private fun mergeNewStarterSkillsIfNeededLocked(
        context: Context,
        existing: List<Skill>,
        prefs: android.content.SharedPreferences
    ): List<Skill> {
        val starters = getStarterSkills()
        val startersById = starters.associateBy { it.id.lowercase(Locale.ROOT) }
        var changed = false
        var current = existing

        if (!prefs.getBoolean(KEY_STARTER_V2_MERGED, false) ||
            !prefs.getBoolean(KEY_STARTER_V4_MERGED, false) ||
            !prefs.getBoolean(KEY_STARTER_V5_MERGED, false) ||
            !prefs.getBoolean(KEY_STARTER_V6_MERGED, false) ||
            !prefs.getBoolean(KEY_STARTER_V7_MERGED, false)
        ) {
            val existingIds = current.map { it.id.lowercase(Locale.ROOT) }.toSet()
            val missing = starters.filter { it.id.lowercase(Locale.ROOT) !in existingIds }
            if (missing.isNotEmpty()) {
                current = current + missing
                changed = true
            }
            prefs.edit()
                .putBoolean(KEY_STARTER_V2_MERGED, true)
                .putBoolean(KEY_STARTER_V4_MERGED, true)
                .putBoolean(KEY_STARTER_V5_MERGED, true)
                .putBoolean(KEY_STARTER_V6_MERGED, true)
                .putBoolean(KEY_STARTER_V7_MERGED, true)
                .commit()
        }

        if (!prefs.getBoolean(KEY_STARTER_V3_MIGRATED, false)) {
            val asyncMiningIds = setOf(
                "minewood",
                "gatherstone",
                "craftwoodenpickaxe",
                "mineironore",
                "buildhouseinplains"
            )
            current = current.map { skill ->
                val key = skill.id.lowercase(Locale.ROOT)
                val updatedStarter = startersById[key]
                if (key in asyncMiningIds && updatedStarter != null) {
                    changed = true
                    skill.copy(
                        description = updatedStarter.description,
                        code = updatedStarter.code
                    )
                } else {
                    skill
                }
            }
            prefs.edit().putBoolean(KEY_STARTER_V3_MIGRATED, true).apply()
        }

        if (changed) {
            saveSkillsLocked(context, current)
        }
        return current
    }

    fun isAutoSaveEnabled(context: Context): Boolean {
        ensureLoaded(context)
        return _autoSaveFlow.value
    }

    fun setAutoSaveEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_AUTO_SAVE, enabled).apply()
        _autoSaveFlow.value = enabled
    }

    fun getAllSkills(context: Context): List<Skill> {
        synchronized(lock) {
            val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val loaded = mergeNewStarterSkillsIfNeededLocked(context, loadSkillsLocked(context), prefs)
            _skillsFlow.value = loaded
            initialized = true
            return loaded
        }
    }

    fun findSkillById(context: Context, idOrName: String): Skill? {
        val target = idOrName.trim()
        if (target.isEmpty()) return null
        val skills = getAllSkills(context)
        return skills.firstOrNull { it.id.equals(target, ignoreCase = true) }
            ?: skills.firstOrNull { it.name.equals(target, ignoreCase = true) }
            ?: skills.firstOrNull { sanitizeSkillId(it.name).equals(sanitizeSkillId(target), ignoreCase = true) }
    }

    fun saveSkill(
        context: Context,
        name: String,
        description: String,
        code: String,
        embedding: List<Float> = emptyList(),
        preferredId: String? = null
    ): Skill {
        val cleanName = name.trim().ifBlank { "customSkill" }
        val cleanId = sanitizeSkillId(preferredId?.takeIf { it.isNotBlank() } ?: cleanName)
        val cleanDesc = description.trim().ifBlank { "Skill untuk $cleanName" }
        val cleanCode = code.trim()
        val now = System.currentTimeMillis()

        synchronized(lock) {
            val entries = loadSkillsLocked(context).toMutableList()
            val existingIdx = entries.indexOfFirst {
                it.id.equals(cleanId, ignoreCase = true) ||
                    it.name.equals(cleanName, ignoreCase = true)
            }

            val saved = if (existingIdx >= 0) {
                val existing = entries[existingIdx]
                val updated = existing.copy(
                    name = cleanName,
                    description = cleanDesc,
                    code = cleanCode,
                    embedding = if (embedding.isNotEmpty()) embedding else existing.embedding
                )
                entries[existingIdx] = updated
                updated
            } else {
                val created = Skill(
                    id = cleanId,
                    name = cleanName,
                    description = cleanDesc,
                    code = cleanCode,
                    embedding = embedding,
                    createdAt = now,
                    successCount = 0,
                    failureCount = 0
                )
                entries.add(created)
                created
            }

            saveSkillsLocked(context, entries)
            _skillsFlow.value = entries.toList()
            initialized = true
            return saved
        }
    }

    fun searchSkills(
        context: Context,
        query: String,
        limit: Int = 5,
        queryEmbedding: List<Float> = emptyList()
    ): List<Skill> {
        val all = getAllSkills(context)
        if (all.isEmpty()) return emptyList()

        val normalizedQuery = query.trim().lowercase(Locale.ROOT)
        if (normalizedQuery.isEmpty()) {
            return all
                .sortedByDescending { it.successCount - it.failureCount }
                .take(limit.coerceAtLeast(1))
        }

        val tokens = normalizedQuery
            .split(Regex("[^a-z0-9_]+"))
            .map { it.trim() }
            .filter { it.length >= 2 }

        val scored = all.map { skill ->
            val idLower = skill.id.lowercase(Locale.ROOT)
            val nameLower = skill.name.lowercase(Locale.ROOT)
            val descLower = skill.description.lowercase(Locale.ROOT)
            val haystack = "$idLower $nameLower $descLower"

            var score = 0.0
            if (nameLower.contains(normalizedQuery) || idLower.contains(normalizedQuery)) {
                score += 6.0
            }
            if (descLower.contains(normalizedQuery)) {
                score += 4.0
            }

            for (token in tokens) {
                if (idLower.contains(token) || nameLower.contains(token)) {
                    score += 3.0
                } else if (descLower.contains(token)) {
                    score += 2.0
                } else if (matchesBilingualSynonym(token, haystack)) {
                    score += 1.8
                }
            }

            if (queryEmbedding.isNotEmpty() && skill.embedding.isNotEmpty() &&
                queryEmbedding.size == skill.embedding.size
            ) {
                score += cosineSimilarity(queryEmbedding, skill.embedding) * 5.0
            }

            val totalAttempts = skill.successCount + skill.failureCount
            if (totalAttempts > 0) {
                val successRate = skill.successCount.toDouble() / totalAttempts.toDouble()
                score += successRate * 1.2
            }

            skill to score
        }

        val matched = scored
            .filter { it.second > 0.0 }
            .sortedByDescending { it.second }
            .map { it.first }
            .take(limit.coerceAtLeast(1))

        return if (matched.isNotEmpty()) {
            matched
        } else {
            // Fall back to top reliable skills so AI always sees available reusable primitives
            all.sortedByDescending { it.successCount - it.failureCount }
                .take(limit.coerceAtLeast(1))
        }
    }

    fun deleteSkill(context: Context, id: String): Boolean {
        synchronized(lock) {
            val entries = loadSkillsLocked(context).toMutableList()
            val removed = entries.removeAll { it.id.equals(id, ignoreCase = true) }
            if (removed) {
                saveSkillsLocked(context, entries)
                _skillsFlow.value = entries.toList()
            }
            return removed
        }
    }

    fun incrementSuccess(context: Context, id: String) {
        updateCounter(context, id, isSuccess = true)
    }

    fun incrementFailure(context: Context, id: String) {
        updateCounter(context, id, isSuccess = false)
    }

    private fun updateCounter(context: Context, id: String, isSuccess: Boolean) {
        synchronized(lock) {
            val entries = loadSkillsLocked(context).toMutableList()
            val idx = entries.indexOfFirst { it.id.equals(id, ignoreCase = true) }
            if (idx < 0) return
            val old = entries[idx]
            entries[idx] = if (isSuccess) {
                old.copy(successCount = old.successCount + 1)
            } else {
                old.copy(failureCount = old.failureCount + 1)
            }
            saveSkillsLocked(context, entries)
            _skillsFlow.value = entries.toList()
        }
    }

    fun formatSkillsForPrompt(skills: List<Skill>): String {
        if (skills.isEmpty()) return "- (belum ada skill tersimpan)"
        return skills.joinToString("\n") { skill ->
            val stats = if (skill.successCount + skill.failureCount > 0) {
                " [ok:${skill.successCount}/fail:${skill.failureCount}]"
            } else {
                ""
            }
            "- ${skill.id}: \"${skill.description}\"$stats"
        }
    }

    fun generateSkillCode(
        actionSequence: List<String>,
        skillName: String = "learnedSkill"
    ): String {
        val fnName = sanitizeSkillId(skillName)
        val steps = mutableListOf<String>()
        var minedWood = false
        var minedStone = false
        var attackedZombie = false

        for (raw in actionSequence) {
            try {
                val obj = JSONObject(raw)
                val action = obj.optString("action", "").lowercase(Locale.ROOT)
                when (action) {
                    "move_to" -> {
                        val pos = obj.optJSONObject("pos")
                        if (pos != null) {
                            steps.add(
                                "  moveTo({ x: ${pos.optInt("x")}, y: ${pos.optInt("y", 64)}, z: ${pos.optInt("z")} });"
                            )
                        }
                    }
                    "mine_block" -> {
                        val reason = obj.optString("reason", "").lowercase(Locale.ROOT)
                        when {
                            reason.contains("kayu") || reason.contains("wood") || reason.contains("pohon") -> {
                                if (!minedWood) {
                                    minedWood = true
                                    steps.add("  const __wood = findNearestBlock('wood');")
                                    steps.add("  if (__wood) { moveTo(__wood.pos); await mineBlock(__wood.pos); }")
                                }
                            }
                            reason.contains("batu") || reason.contains("stone") -> {
                                if (!minedStone) {
                                    minedStone = true
                                    steps.add("  const __stone = findNearestBlock('stone');")
                                    steps.add("  if (__stone) { moveTo(__stone.pos); await mineBlock(__stone.pos); }")
                                }
                            }
                            else -> {
                                val pos = obj.optJSONObject("pos")
                                if (pos != null) {
                                    steps.add(
                                        "  await mineBlock({ x: ${pos.optInt("x")}, y: ${pos.optInt("y", 64)}, z: ${pos.optInt("z")} });"
                                    )
                                }
                            }
                        }
                    }
                    "place_block" -> {
                        val block = obj.optString("block", "wood").replace("'", "")
                        val pos = obj.optJSONObject("pos")
                        if (pos != null) {
                            steps.add(
                                "  placeBlock({ x: ${pos.optInt("x")}, y: ${pos.optInt("y", 64)}, z: ${pos.optInt("z")} }, '$block');"
                            )
                        }
                    }
                    "craft" -> {
                        val item = obj.optString("item", "planks").replace("'", "")
                        steps.add("  craft('$item');")
                    }
                    "attack" -> {
                        if (!attackedZombie) {
                            attackedZombie = true
                            val target = obj.optString("target", "zombie").replace("'", "")
                            steps.add("  const __mob = findNearestZombie();")
                            steps.add("  if (__mob) { moveTo(__mob.pos); attack('$target'); }")
                        }
                    }
                }
            } catch (_: Throwable) {
                // Skip invalid decision JSON
            }
        }

        if (steps.isEmpty()) {
            steps.add("  const __wood = findNearestBlock('wood');")
            steps.add("  if (!__wood) return { success: false, error: 'No wood found' };")
            steps.add("  moveTo(__wood.pos);")
            steps.add("  await mineBlock(__wood.pos);")
        }

        return buildString {
            append("async function ").append(fnName).append("() {\n")
            for (line in steps) {
                append(line).append("\n")
            }
            append("  return { success: true, message: 'Skill ").append(fnName).append(" selesai' };\n")
            append("}\n")
            append(fnName).append("();")
        }
    }

    fun sanitizeSkillId(raw: String): String {
        val parts = raw.trim()
            .replace(Regex("[^a-zA-Z0-9\\s_-]"), "")
            .split(Regex("[\\s_-]+"))
            .filter { it.isNotBlank() }

        if (parts.isEmpty()) return "customSkill"
        return parts.mapIndexed { idx, part ->
            val lower = part.lowercase(Locale.ROOT)
            if (idx == 0) {
                lower
            } else {
                lower.replaceFirstChar { it.uppercase(Locale.ROOT) }
            }
        }.joinToString("").take(36)
    }

    private fun matchesBilingualSynonym(token: String, haystack: String): Boolean {
        val groups = listOf(
            setOf("wood", "kayu", "pohon", "tree", "tebang", "mine"),
            setOf("stone", "batu", "rock", "tambang", "mine"),
            setOf("iron", "besi", "ore", "bijih", "gua", "cave"),
            setOf("village", "desa", "villager", "warga", "explore", "jelajah", "pergi"),
            setOf("house", "rumah", "build", "bangun", "plains", "padang", "dinding", "wall", "place"),
            setOf("zombie", "mob", "musuh", "serang", "attack", "fight", "bunuh"),
            setOf("craft", "buat", "pickaxe", "beliung", "planks", "papan", "alat", "table", "meja"),
            setOf("eat", "makan", "food", "makanan", "lapar", "hunger", "apple", "bread", "meat", "daging", "roti", "apel"),
            setOf("smelt", "masak", "bakar", "furnace", "tungku", "ingot", "charcoal", "coal", "batubara"),
            setOf("armor", "baju", "zirah", "helmet", "helm", "chestplate", "leggings", "boots", "sepatu", "defense", "equip", "pakai", "lindung", "leather", "diamond"),
            setOf("enchant", "enchanting", "sihir", "lapis", "sharpness", "protection", "efficiency", "unbreaking", "xp", "level", "exp", "obsidian", "book"),
            setOf("trade", "dagang", "tukar", "beli", "jual", "emerald", "villager", "warga", "shop"),
            setOf("boss", "dragon", "ender", "naga", "lawan", "fight", "portal", "arena", "egg", "telur"),
            setOf("redstone", "wire", "kabel", "lever", "tuas", "piston", "sirkuit", "circuit", "button", "torch", "pintu", "door"),
            setOf("potion", "ramuan", "brew", "racik", "brewing", "speed", "strength", "healing", "regen", "poison", "minum", "drink", "bottle"),
            setOf("fish", "ikan", "mancing", "fishing", "pancing", "rod", "air", "water", "cook", "masak"),
            setOf("farm", "tani", "kebun", "farmland", "hoe", "cangkul", "till", "seed", "bibit", "plant", "tanam", "wheat", "carrot", "potato", "panen", "harvest", "bone", "pupuk"),
            setOf("zip", "backup", "cadangkan", "simpan", "save", "arsip", "archive", "folder", "direktori", "directory", "extract", "ekstrak", "unzip", "blueprint", "skema", "list", "lihat", "isi", "delete", "hapus", "remove", "file", "world", "dunia")
        )
        return groups.any { group ->
            token in group && group.any { synonym -> haystack.contains(synonym) }
        }
    }

    private fun cosineSimilarity(a: List<Float>, b: List<Float>): Double {
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            normA += a[i] * a[i]
            normB += b[i] * b[i]
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom == 0.0) 0.0 else dot / denom
    }

    private fun getStarterSkills(): List<Skill> {
        val now = System.currentTimeMillis()
        return listOf(
            Skill(
                id = "mineWood",
                name = "Mine Wood",
                description = "Menambang kayu memakai axe (lebih cepat) atau tangan kosong dengan progress bar",
                code = """
async function mineWood() {
  const tree = findNearestBlock('wood');
  if (!tree) return { success: false, error: 'No wood found' };
  const axe = steve.tools && steve.tools.axe;
  const toolLabel = axe ? (axe.tier + '_axe') : 'tangan kosong';
  moveTo(tree.pos);
  const res = await mineBlock(tree.pos);
  return {
    success: res.success !== false,
    mined: tree.pos,
    tool: toolLabel,
    message: res.msg || ('Kayu ditambang dengan ' + toolLabel)
  };
}
mineWood();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "gatherStone",
                name = "Gather Stone",
                description = "Menambang batu terdekat dengan pickaxe (auto-craft wooden_pickaxe jika hilang)",
                code = """
async function gatherStone() {
  if (!(steve.tools && steve.tools.pickaxe)) {
    const c = craft('wooden_pickaxe');
    if (!c.success) return { success: false, error: 'Need better tool: ' + (c.msg || 'butuh wooden_pickaxe') };
  }
  const rock = findNearestBlock('stone');
  if (!rock) return { success: false, error: 'No stone found' };
  moveTo(rock.pos);
  const res = await mineBlock(rock.pos);
  return { success: res.success !== false, mined: rock.pos, error: res.error, message: res.msg || 'Batu ditambang' };
}
gatherStone();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "attackZombie",
                name = "Attack Zombie",
                description = "Mendekati dan menyerang zombie terdekat",
                code = """
function attackZombie() {
  const zombie = findNearestZombie();
  if (!zombie) return { success: false, error: 'No zombie found' };
  moveTo(zombie.pos);
  const res = attack('zombie');
  return { success: res.success !== false, target: zombie.pos, message: res.msg || 'Zombie diserang' };
}
attackZombie();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "craftWoodenPickaxe",
                name = "Craft Wooden Pickaxe",
                description = "Membuat wooden pickaxe dari kayu di inventory",
                code = """
async function craftWoodenPickaxe() {
  const inv = getInventory();
  if ((inv.wood || 0) < 3) {
    const tree = findNearestBlock('wood');
    if (tree) {
      moveTo(tree.pos);
      await mineBlock(tree.pos);
    }
  }
  const res = craft('wooden_pickaxe');
  return { success: res.success !== false, message: res.msg || 'Craft wooden pickaxe' };
}
craftWoodenPickaxe();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "exploreVillage",
                name = "Explore Village",
                description = "Pergi ke desa terdekat dan temui villager",
                code = """
function exploreVillage() {
  const village = window.gameState && window.gameState.village;
  if (!village || !village.pos) return { success: false, error: "No village in world" };
  const targetPos = village.pos;
  moveTo(targetPos);
  const dist = distance(steve.pos, targetPos);
  if (dist < 3) {
    return { success: true, message: "Arrived at village", village: targetPos };
  }
  return { success: true, message: "Moving to village", target: targetPos };
}
exploreVillage();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "mineIronOre",
                name = "Mine Iron Ore",
                description = "Upgrade ke stone pickaxe jika perlu lalu tambang iron ore di gua terdekat",
                code = """
async function mineIronOre() {
  const pick = steve.tools && steve.tools.pickaxe;
  const tierRank = { wooden: 1, stone: 2, iron: 3 };
  if (!pick || (tierRank[pick.tier] || 0) < 2) {
    if (!pick) {
      const wp = craft('wooden_pickaxe');
      if (!wp.success) return { success: false, error: 'Need better tool: tidak bisa craft wooden_pickaxe' };
    }
    let tries = 0;
    while ((steve.inventory.stone || 0) < 3 && tries < 3) {
      const rock = findNearestBlock('stone');
      if (!rock) break;
      moveTo(rock.pos);
      const sr = await mineBlock(rock.pos);
      if (!sr.success) return { success: false, error: sr.error || sr.msg };
      tries++;
    }
    const sp = craft('stone_pickaxe');
    if (!sp.success) return { success: false, error: 'Need stone_pickaxe: ' + (sp.msg || 'bahan kurang') };
  }
  const caves = (window.gameState && window.gameState.caves) || [];
  if (caves.length === 0) return { success: false, error: "No caves found" };
  let nearestCave = caves[0];
  let minDist = distance(steve.pos, caves[0].pos);
  for (const cave of caves) {
    const d = distance(steve.pos, cave.pos);
    if (d < minDist) { minDist = d; nearestCave = cave; }
  }
  const ironOre = findNearestBlock('iron_ore', nearestCave.pos, 12);
  if (!ironOre) return { success: false, error: "No iron ore in cave" };
  moveTo(ironOre.pos);
  const res = await mineBlock(ironOre.pos);
  if (!res.success) return { success: false, error: res.error || res.msg || "Failed to mine iron ore" };
  return { success: true, message: res.msg || "Mined iron ore", pos: ironOre.pos };
}
mineIronOre();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "buildHouseInPlains",
                name = "Build House In Plains",
                description = "Bangun rumah di biome plains (menambang kayu secara timed dengan axe)",
                code = """
async function buildHouseInPlains() {
  const plainsPos = findBiome('plains', steve.pos);
  if (!plainsPos) return { success: false, error: "No plains biome nearby" };
  let attempts = 0;
  while (((steve.inventory.wood || 0) * 4 + (steve.inventory.planks || 0)) < 60 && attempts < 10) {
    const tree = findNearestBlock('wood');
    if (!tree) break;
    moveTo(tree.pos);
    const mr = await mineBlock(tree.pos);
    if (!mr.success) break;
    attempts++;
  }
  // Ubah kayu menjadi planks (1 wood = 4 planks) agar cukup untuk rumah 5x3x5 penuh
  while ((steve.inventory.wood || 0) > 0 && (steve.inventory.planks || 0) < 96) {
    const c = craft('planks');
    if (!c.success) break;
  }
  const mat = (steve.inventory.planks || 0) >= 20 ? 'planks' : 'wood';
  moveTo(plainsPos);
  const basePos = [plainsPos[0], plainsPos[1], plainsPos[2]];
  let placed = 0;
  for (let x = 0; x < 5; x++) {
    for (let z = 0; z < 5; z++) {
      if (placeBlock([basePos[0] + x, basePos[1], basePos[2] + z], mat).success) placed++;
    }
  }
  for (let y = 1; y < 4; y++) {
    for (let x = 0; x < 5; x++) {
      if (placeBlock([basePos[0] + x, basePos[1] + y, basePos[2]], mat).success) placed++;
      if (!(x === 2 && y <= 2)) {
        if (placeBlock([basePos[0] + x, basePos[1] + y, basePos[2] + 4], mat).success) placed++;
      }
    }
    for (let z = 1; z < 4; z++) {
      if (placeBlock([basePos[0], basePos[1] + y, basePos[2] + z], mat).success) placed++;
      if (placeBlock([basePos[0] + 4, basePos[1] + y, basePos[2] + z], mat).success) placed++;
    }
  }
  for (let x = 0; x < 5; x++) {
    for (let z = 0; z < 5; z++) {
      if (placeBlock([basePos[0] + x, basePos[1] + 4, basePos[2] + z], mat).success) placed++;
    }
  }
  if (placed === 0) return { success: false, error: "Not enough wood/planks to build house" };
  return { success: true, message: "House built in plains (" + placed + " blok " + mat + ")", pos: basePos };
}
buildHouseInPlains();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "eatFood",
                name = "Eat Food",
                description = "Cari makanan di inventory, makan, dan pulihkan hunger Steve",
                code = """
function eatFoodSkill() {
  const food = (steve && steve.food) || {};
  const priority = ['cooked_meat', 'bread', 'apple', 'raw_meat'];
  const pick = priority.find(f => (food[f] || 0) > 0);
  if (!pick) return { success: false, error: 'Tidak ada makanan di inventory' };
  const res = window.eatFood(pick);
  return {
    success: res.success !== false,
    food: pick,
    hunger: steve.hunger,
    error: res.error,
    message: res.msg || ('Makan ' + pick)
  };
}
eatFoodSkill();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "makeCraftingTable",
                name = "Make Crafting Table",
                description = "Buat crafting_table dari 4 wood lalu taruh di dekat Steve",
                code = """
async function makeCraftingTable() {
  let tries = 0;
  while ((steve.inventory.wood || 0) < 4 && tries < 4) {
    const tree = findNearestBlock('wood');
    if (!tree) break;
    moveTo(tree.pos);
    const mr = await mineBlock(tree.pos);
    if (!mr.success) break;
    tries++;
  }
  const res = craft('crafting_table');
  if (!res.success) return { success: false, error: res.msg || 'Gagal membuat crafting_table' };
  const placePos = [steve.pos.x - 1, steve.pos.y, steve.pos.z];
  placeBlock(placePos, 'crafting_table');
  return { success: true, message: 'Crafting table dibuat & ditaruh di dekat Steve', pos: placePos };
}
makeCraftingTable();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "makeFurnace",
                name = "Make Furnace",
                description = "Buat furnace dari 8 stone lalu taruh di dekat Steve",
                code = """
async function makeFurnace() {
  let tries = 0;
  while ((steve.inventory.stone || 0) < 8 && tries < 8) {
    const rock = findNearestBlock('stone');
    if (!rock) break;
    moveTo(rock.pos);
    const mr = await mineBlock(rock.pos);
    if (!mr.success) break;
    tries++;
  }
  const res = craft('furnace');
  if (!res.success) return { success: false, error: res.msg || 'Gagal membuat furnace' };
  const placePos = [steve.pos.x + 1, steve.pos.y, steve.pos.z];
  placeBlock(placePos, 'furnace');
  return { success: true, message: 'Furnace dibuat & ditaruh di dekat Steve', pos: placePos };
}
makeFurnace();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "craftAtTable",
                name = "Craft At Table",
                description = "Craft resep 3x3 di crafting_table terdekat (auto-dekat meja)",
                code = """
function craftAtTableSkill() {
  let table = window.findNearestStation && window.findNearestStation('crafting_table', 2.1);
  if (!table) {
    const nearTable = findNearestBlock('crafting_table', steve.pos, 32);
    if (nearTable) {
      moveTo({ x: nearTable.pos.x + 1, y: nearTable.pos.y, z: nearTable.pos.z });
      table = window.findNearestStation('crafting_table', 2.1);
    } else if ((steve.inventory.crafting_table || 0) > 0) {
      placeBlock([steve.pos.x - 1, steve.pos.y, steve.pos.z], 'crafting_table');
      table = window.findNearestStation('crafting_table', 2.1);
    }
  }
  if (!table) return { success: false, error: 'Need crafting_table nearby (< 2 blok)' };
  const res = window.craftAtTable('stone_pickaxe');
  if (!res.success) {
    const alt = window.craftAtTable('wooden_pickaxe');
    return {
      success: alt.success !== false,
      error: alt.error || res.msg,
      message: alt.msg || res.msg
    };
  }
  return { success: true, message: res.msg || 'Craft di crafting_table berhasil' };
}
craftAtTableSkill();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "smeltIron",
                name = "Smelt Iron",
                description = "Smelt iron_ore dengan coal/charcoal menjadi iron_ingot di furnace",
                code = """
async function smeltIron() {
  let furn = window.findNearestStation && window.findNearestStation('furnace', 2.1);
  if (!furn) {
    const nearF = findNearestBlock('furnace', steve.pos, 32);
    if (nearF) {
      moveTo({ x: nearF.pos.x - 1, y: nearF.pos.y, z: nearF.pos.z });
      furn = window.findNearestStation('furnace', 2.1);
    } else if ((steve.inventory.furnace || 0) > 0) {
      placeBlock([steve.pos.x + 1, steve.pos.y, steve.pos.z], 'furnace');
      furn = window.findNearestStation('furnace', 2.1);
    }
  }
  if (!furn) return { success: false, error: 'Need furnace nearby (< 2 blok)' };
  const res = await window.smeltInFurnace('iron_ore', 'coal_ore');
  return {
    success: res.success !== false,
    error: res.error,
    message: res.msg || 'Smelting iron_ore selesai'
  };
}
smeltIron();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "craftArmor",
                name = "Craft Armor",
                description = "Craft & pakai armor (leather/iron/diamond) di crafting_table terdekat",
                code = """
function craftArmorSkill() {
  let table = window.findNearestStation && window.findNearestStation('crafting_table', 2.1);
  if (!table) {
    const nearT = findNearestBlock('crafting_table', steve.pos, 32);
    if (nearT) {
      moveTo({ x: nearT.pos.x + 1, y: nearT.pos.y, z: nearT.pos.z });
      table = window.findNearestStation('crafting_table', 2.1);
    }
  }
  if (!table) return { success: false, error: 'Butuh crafting_table di dekat Steve' };
  const inv = getInventory();
  const candidates = [
    ['chestplate', 'diamond', 8],
    ['helmet', 'diamond', 5],
    ['boots', 'diamond', 4],
    ['chestplate', 'iron', 8],
    ['helmet', 'iron', 5],
    ['chestplate', 'leather', 8],
    ['helmet', 'leather', 5],
    ['boots', 'leather', 4]
  ];
  for (const [slot, mat, cost] of candidates) {
    const matKey = mat === 'iron' ? 'iron_ingot' : mat;
    if ((inv[matKey] || 0) >= cost) {
      const res = window.craftArmor(slot, mat);
      return { success: res.success !== false, error: res.error, message: res.msg || ('Craft ' + mat + '_' + slot) };
    }
  }
  return { success: false, error: 'Bahan armor tidak cukup (butuh leather/iron_ingot/diamond)' };
}
craftArmorSkill();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "equipArmor",
                name = "Equip Armor",
                description = "Pakai armor terbaik dari inventory ke semua slot kosong Steve",
                code = """
function equipArmorSkill() {
  const slots = ['helmet', 'chestplate', 'leggings', 'boots'];
  const equipped = [];
  for (const slot of slots) {
    const res = window.equipArmor(slot, '');
    if (res && res.success) equipped.push(res.armor);
  }
  if (equipped.length === 0) {
    return { success: false, error: 'Tidak ada armor di inventory untuk dipakai' };
  }
  return { success: true, equipped: equipped, message: 'Armor dipakai: ' + equipped.join(', ') };
}
equipArmorSkill();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "makeEnchantingTable",
                name = "Make Enchanting Table",
                description = "Buat enchanting_table dari 4 obsidian + 2 diamond + 1 book lalu taruh dekat Steve",
                code = """
function makeEnchantingTable() {
  const res = craft('enchanting_table');
  if (!res.success) return { success: false, error: res.msg || 'Bahan kurang (4 obsidian + 2 diamond + 1 book)' };
  const placePos = [steve.pos.x, steve.pos.y, steve.pos.z - 1];
  placeBlock(placePos, 'enchanting_table');
  return { success: true, message: 'Enchanting table dibuat & ditaruh di dekat Steve', pos: placePos };
}
makeEnchantingTable();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "enchantItem",
                name = "Enchant Item",
                description = "Enchant pickaxe/sword/armor di enchanting_table memakai XP & lapis_lazuli",
                code = """
function enchantItemSkill() {
  let table = window.findNearestStation && window.findNearestStation('enchanting_table', 2.6);
  if (!table) {
    const nearE = findNearestBlock('enchanting_table', steve.pos, 32);
    if (nearE) {
      moveTo({ x: nearE.pos.x, y: nearE.pos.y, z: nearE.pos.z + 1 });
      table = window.findNearestStation('enchanting_table', 2.6);
    }
  }
  if (!table) return { success: false, error: 'Butuh enchanting_table di dekat Steve' };
  const res = window.enchantItem('pickaxe', 'Efficiency', 1);
  return { success: res.success !== false, error: res.error, message: res.msg || 'Enchant pickaxe selesai' };
}
enchantItemSkill();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "getXP",
                name = "Get XP",
                description = "Cek jumlah XP dan level Steve saat ini",
                code = """
function checkXP() {
  const info = window.getXP ? window.getXP() : { xp: steve.xp || 0, level: Math.floor((steve.xp || 0) / 5) + 1 };
  return { success: true, xp: info.xp, level: info.level, message: 'XP Steve: ' + info.xp + ' (Lv.' + info.level + ')' };
}
checkXP();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "tradeWithVillager",
                name = "Trade With Villager",
                description = "Dekati villager lalu tukar 10 wood -> 1 emerald atau 1 emerald -> 3 bread",
                code = """
function tradeSkill() {
  const inv = getInventory();
  let tradeIdx = -1;
  if ((inv.wood || 0) >= 10) tradeIdx = 0;
  else if ((inv.emerald || 0) >= 1) tradeIdx = 1;
  else if ((inv.iron_ingot || 0) >= 5) tradeIdx = 2;
  else if ((inv.stone || 0) >= 20) tradeIdx = 4;
  if (tradeIdx < 0) return { success: false, error: 'Item tidak cukup untuk trade villager' };
  const res = window.tradeWithVillager(null, tradeIdx);
  return { success: res.success !== false, error: res.error, message: res.msg || 'Trade villager selesai' };
}
tradeSkill();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "fightBoss",
                name = "Fight Boss",
                description = "Spawn & lawan boss Ender Dragon (attack, dodge, dan heal otomatis)",
                code = """
async function fightBossSkill() {
  const res = await window.fightBoss();
  return {
    success: res.success !== false,
    defeated: !!res.defeated,
    hp: res.hp,
    error: res.error,
    message: res.msg || 'Pertarungan melawan Ender Dragon selesai'
  };
}
fightBossSkill();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "placeRedstone",
                name = "Place Redstone",
                description = "Taruh redstone_wire di samping Steve",
                code = """
function placeRedstoneSkill() {
  const res = window.placeRedstone('redstone_wire');
  return { success: res.success !== false, error: res.error, message: res.msg || 'Redstone wire ditaruh' };
}
placeRedstoneSkill();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "activateLever",
                name = "Activate Lever",
                description = "Toggle lever atau tekan button redstone terdekat",
                code = """
function activateLeverSkill() {
  const res = window.activateLever();
  return { success: res.success !== false, active: res.active, error: res.error, message: res.msg || 'Lever diaktifkan' };
}
activateLeverSkill();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "buildPistonDoor",
                name = "Build Piston Door",
                description = "Bangun sirkuit redstone sederhana: lever -> wire -> piston -> pintu kayu",
                code = """
function buildPistonDoorSkill() {
  const res = window.buildPistonDoor();
  return { success: res.success !== false, error: res.error, message: res.msg || 'Sirkuit piston door dibangun' };
}
buildPistonDoorSkill();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "makeBrewingStand",
                name = "Make Brewing Stand",
                description = "Craft brewing_stand lalu taruh di dekat Steve",
                code = """
function makeBrewingStandSkill() {
  const res = window.makeBrewingStand();
  return { success: res.success !== false, error: res.error, message: res.msg || 'Brewing stand dibuat' };
}
makeBrewingStandSkill();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "brewPotion",
                name = "Brew Potion",
                description = "Racik potion di brewing_stand (water_bottle + sugar/blaze_powder/ghast_tear/dll.)",
                code = """
async function brewPotionSkill() {
  const inv = getInventory();
  const ing = ['glistering_melon', 'sugar', 'blaze_powder', 'ghast_tear', 'spider_eye'].find(k => (inv[k] || 0) > 0) || 'sugar';
  const res = await window.brewPotion(ing);
  return { success: res.success !== false, potion: res.potion, error: res.error, message: res.msg || 'Potion selesai diracik' };
}
brewPotionSkill();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "drinkPotion",
                name = "Drink Potion",
                description = "Minum potion (healing jika HP rendah, atau speed/strength)",
                code = """
function drinkPotionSkill() {
  const stock = (steve && steve.potionStock) || {};
  let type = 'healing';
  if (steve.health >= 12 || (stock.healing || 0) <= 0) {
    type = ['speed', 'strength', 'regeneration', 'healing'].find(t => (stock[t] || 0) > 0) || 'healing';
  }
  const res = window.drinkPotion(type);
  return { success: res.success !== false, type: type, error: res.error, message: res.msg || ('Minum potion ' + type) };
}
drinkPotionSkill();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "craftFishingRod",
                name = "Craft Fishing Rod",
                description = "Craft fishing_rod dari 3 stick + 2 string",
                code = """
function craftFishingRodSkill() {
  const res = window.craftFishingRod();
  return { success: res.success !== false, error: res.error, message: res.msg || 'Fishing rod dibuat' };
}
craftFishingRodSkill();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "fishInWater",
                name = "Fish In Water",
                description = "Lempar fishing_rod di dekat air, tunggu 5-15 detik, dan dapatkan ikan/harta",
                code = """
async function fishInWaterSkill() {
  const res = await window.fishInWater();
  return { success: res.success !== false, item: res.item, error: res.error, message: res.msg || 'Memancing selesai' };
}
fishInWaterSkill();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "cookFish",
                name = "Cook Fish",
                description = "Smelt raw_fish menjadi cooked_fish di furnace terdekat",
                code = """
async function cookFishSkill() {
  const res = await window.cookFish();
  return { success: res.success !== false, error: res.error, message: res.msg || 'Memasak ikan selesai' };
}
cookFishSkill();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "craftHoe",
                name = "Craft Hoe",
                description = "Craft hoe (wooden/stone/iron) untuk mengolah tanah pertanian",
                code = """
function craftHoeSkill() {
  const res = window.craftHoe('wooden');
  return { success: res.success !== false, error: res.error, message: res.msg || 'Hoe dibuat' };
}
craftHoeSkill();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "tillSoil",
                name = "Till Soil",
                description = "Ubah blok dirt/grass menjadi farmland menggunakan hoe",
                code = """
function tillSoilSkill() {
  const res = window.tillSoil();
  return { success: res.success !== false, error: res.error, message: res.msg || 'Tanah diolah jadi farmland' };
}
tillSoilSkill();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "plantSeeds",
                name = "Plant Seeds",
                description = "Tanam bibit (wheat/carrot/potato) di blok farmland terdekat",
                code = """
function plantSeedsSkill() {
  const seeds = (steve && steve.seeds) || {};
  const crop = ['wheat', 'carrot', 'potato'].find(k => (seeds[k] || 0) > 0) || 'wheat';
  const res = window.plantSeeds(null, crop);
  return { success: res.success !== false, crop: crop, error: res.error, message: res.msg || ('Menanam ' + crop) };
}
plantSeedsSkill();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "harvestCrops",
                name = "Harvest Crops",
                description = "Panen tanaman yang sudah matang (tahap 4/4) untuk hasil & bibit",
                code = """
function harvestCropsSkill() {
  const res = window.harvestCrops();
  return { success: res.success !== false, error: res.error, message: res.msg || 'Panen tanaman selesai' };
}
harvestCropsSkill();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "useBoneMeal",
                name = "Use Bone Meal",
                description = "Gunakan bone_meal untuk mempercepat pertumbuhan tanaman 1 tahap",
                code = """
function useBoneMealSkill() {
  const res = window.useBoneMeal();
  return { success: res.success !== false, error: res.error, message: res.msg || 'Bone meal dipakai' };
}
useBoneMealSkill();
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "saveWorldToZip",
                name = "Save World to ZIP",
                description = "Simpan state dunia block & blueprint ke folder lalu backup sebagai file ZIP (args: name, dest)",
                code = """
                    // KOTLIN_ZIP_SKILL:saveWorldToZip
                    // Args: "<name>\n---\n<dest>" atau JSON {"name":"backup1","dest":"/sdcard/Xelosgano/block_world/backup1.zip"}
                    // Menjalankan ZipFolderHelper.createFolder() + createZip() murni di Kotlin (tanpa root).
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "extractBlueprintZip",
                name = "Extract Blueprint ZIP",
                description = "Ekstrak file ZIP blueprint ke folder blueprint dunia block (args: zipPath)",
                code = """
                    // KOTLIN_ZIP_SKILL:extractBlueprintZip
                    // Args: "<zipPath>" atau JSON {"zipPath":"/sdcard/Xelosgano/block_world/blueprint.zip"}
                    // Menjalankan ZipFolderHelper.extractZip() murni di Kotlin (tanpa root).
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "listBlueprintZips",
                name = "List Blueprint ZIPs",
                description = "Lihat daftar dan isi semua file ZIP blueprint / backup dunia block",
                code = """
                    // KOTLIN_ZIP_SKILL:listBlueprintZips
                    // Args: (kosong)
                    // Menjalankan ZipFolderHelper.listZipContents() murni di Kotlin (tanpa root).
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "makeWorldFolder",
                name = "Make World Folder",
                description = "Buat folder baru di /sdcard/Xelosgano/block_world/ (args: path)",
                code = """
                    // KOTLIN_ZIP_SKILL:makeWorldFolder
                    // Args: "<path>" (relatif ke folder dunia block atau path di dalamnya)
                    // Menjalankan ZipFolderHelper.createFolder() murni di Kotlin (tanpa root).
                """.trimIndent(),
                createdAt = now
            ),
            Skill(
                id = "deleteWorldFile",
                name = "Delete World File",
                description = "Hapus file atau folder di dalam folder dunia block dengan konfirmasi (args: path)",
                code = """
                    // KOTLIN_ZIP_SKILL:deleteWorldFile
                    // Args: "<path>\nconfirm" atau JSON {"path":"folder_lama","confirm":true}
                    // Menjalankan ZipFolderHelper.deletePath() murni di Kotlin (tanpa root).
                """.trimIndent(),
                createdAt = now
            )
        )
    }

    private fun resolveReadableFile(context: Context): File? {
        return try {
            val external = File(EXTERNAL_SKILLS_PATH)
            if (external.exists() && external.isFile && external.canRead()) {
                external
            } else {
                val internal = File(context.filesDir, INTERNAL_SKILLS_REL_PATH)
                if (internal.exists() && internal.isFile) internal else null
            }
        } catch (_: Throwable) {
            val internal = File(context.filesDir, INTERNAL_SKILLS_REL_PATH)
            if (internal.exists() && internal.isFile) internal else null
        }
    }

    private fun resolveWritableFile(context: Context): File {
        return try {
            val external = File(EXTERNAL_SKILLS_PATH)
            val parent = external.parentFile
            if (parent != null && (parent.exists() || parent.mkdirs()) && parent.canWrite()) {
                external
            } else {
                File(context.filesDir, INTERNAL_SKILLS_REL_PATH).also {
                    it.parentFile?.mkdirs()
                }
            }
        } catch (_: Throwable) {
            File(context.filesDir, INTERNAL_SKILLS_REL_PATH).also {
                it.parentFile?.mkdirs()
            }
        }
    }

    private fun loadSkillsLocked(context: Context): List<Skill> {
        val file = resolveReadableFile(context)
        if (file == null) {
            val starters = getStarterSkills()
            saveSkillsLocked(context, starters)
            return starters
        }

        return try {
            val raw = file.readText(Charsets.UTF_8).trim()
            if (raw.isEmpty()) {
                val starters = getStarterSkills()
                saveSkillsLocked(context, starters)
                return starters
            }
            val array = JSONArray(raw)
            val list = mutableListOf<Skill>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val embList = mutableListOf<Float>()
                val embArr = obj.optJSONArray("embedding")
                if (embArr != null) {
                    for (j in 0 until embArr.length()) {
                        embList.add(embArr.optDouble(j, 0.0).toFloat())
                    }
                }
                list.add(
                    Skill(
                        id = obj.optString("id", "skill_$i"),
                        name = obj.optString("name", obj.optString("id", "Skill")),
                        description = obj.optString("description", ""),
                        code = obj.optString("code", ""),
                        embedding = embList,
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        successCount = obj.optInt("successCount", 0),
                        failureCount = obj.optInt("failureCount", 0)
                    )
                )
            }
            list
        } catch (t: Throwable) {
            Log.w(TAG, "Gagal membaca skills.json: ${t.message}", t)
            getStarterSkills()
        }
    }

    private fun saveSkillsLocked(context: Context, skills: List<Skill>) {
        val array = JSONArray()
        for (skill in skills) {
            val obj = JSONObject().apply {
                put("id", skill.id)
                put("name", skill.name)
                put("description", skill.description)
                put("code", skill.code)
                put("embedding", JSONArray().apply {
                    skill.embedding.forEach { put(it.toDouble()) }
                })
                put("createdAt", skill.createdAt)
                put("successCount", skill.successCount)
                put("failureCount", skill.failureCount)
            }
            array.put(obj)
        }
        val payload = array.toString(2)

        // Try saving to /sdcard/Xelosgano/skills/block_world/skills.json first;
        // always mirror/fallback to internal filesDir if external is blocked.
        var wroteExternal = false
        try {
            val external = resolveWritableFile(context)
            external.parentFile?.mkdirs()
            external.writeText(payload, Charsets.UTF_8)
            wroteExternal = external.absolutePath == EXTERNAL_SKILLS_PATH
        } catch (t: Throwable) {
            Log.w(TAG, "Gagal menulis skill ke external storage: ${t.message}")
        }

        if (!wroteExternal) {
            try {
                val internal = File(context.filesDir, INTERNAL_SKILLS_REL_PATH)
                internal.parentFile?.mkdirs()
                internal.writeText(payload, Charsets.UTF_8)
            } catch (t: Throwable) {
                Log.e(TAG, "Gagal menulis skill ke internal storage: ${t.message}", t)
            }
        }
    }
}
