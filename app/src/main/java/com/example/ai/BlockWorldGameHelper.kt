package com.example.ai

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class BlockWorldMapSummary(
    val mapSizeLabel: String,
    val biome: String,
    val villageLabel: String,
    val cavesLabel: String,
    val fps: Int
)

data class ToolStatus(
    val tier: String,
    val durability: Int,
    val maxDurability: Int
) {
    val ratio: Float
        get() = if (maxDurability <= 0) 0f else (durability.toFloat() / maxDurability.toFloat()).coerceIn(0f, 1f)
}

data class SteveToolsState(
    val pickaxe: ToolStatus?,
    val axe: ToolStatus?,
    val hoe: ToolStatus? = null
)

data class MiningProgress(
    val active: Boolean,
    val blockType: String,
    val progress: Float,
    val toolUsed: String
)

data class FoodInventory(
    val apple: Int = 0,
    val bread: Int = 0,
    val rawMeat: Int = 0,
    val cookedMeat: Int = 0,
    val rawFish: Int = 0,
    val cookedFish: Int = 0,
    val carrot: Int = 0,
    val potato: Int = 0
) {
    val total: Int get() = apple + bread + rawMeat + cookedMeat + rawFish + cookedFish + carrot + potato
}

data class SteveSurvivalState(
    val health: Int = 20,
    val maxHealth: Int = 20,
    val hunger: Int = 20,
    val maxHunger: Int = 20,
    val food: FoodInventory = FoodInventory()
)

data class StationsState(
    val nearCraftingTable: Boolean = false,
    val nearFurnace: Boolean = false,
    val furnaceDurability: Int = 0,
    val furnaceMaxDurability: Int = 10,
    val nearEnchantingTable: Boolean = false,
    val nearBrewingStand: Boolean = false,
    val nearWater: Boolean = false,
    val nearFarmland: Boolean = false,
    val nearVillager: Boolean = false,
    val villagerName: String = "",
    val nearPortal: Boolean = false,
    val foodCount: Int = 0
)

data class PotionEffectState(
    val type: String,
    val durationSec: Int,
    val effect: String
)

data class BrewingProgress(
    val active: Boolean = false,
    val ingredient: String = "",
    val output: String = "",
    val progress: Float = 0f
)

data class FishingProgress(
    val active: Boolean = false,
    val progress: Float = 0f,
    val lastCatch: String = "",
    val hasRod: Boolean = false
)

data class SeedsState(
    val wheat: Int = 0,
    val carrot: Int = 0,
    val potato: Int = 0
) {
    val total: Int get() = wheat + carrot + potato
}

data class CropState(
    val x: Int,
    val y: Int,
    val z: Int,
    val type: String,
    val stage: Int,
    val mature: Boolean
) {
    val ratio: Float get() = (stage.toFloat() / 4f).coerceIn(0f, 1f)
}

data class RedstoneSummary(
    val wires: Int = 0,
    val pistons: Int = 0,
    val levers: Int = 0,
    val poweredCount: Int = 0,
    val viewMode: Boolean = false
)

data class SmeltingProgress(
    val active: Boolean = false,
    val input: String = "",
    val fuel: String = "",
    val output: String = "",
    val progress: Float = 0f
)

data class ArmorState(
    val helmet: String = "",
    val chestplate: String = "",
    val leggings: String = "",
    val boots: String = "",
    val helmetDurability: Int = 0,
    val chestplateDurability: Int = 0,
    val leggingsDurability: Int = 0,
    val bootsDurability: Int = 0,
    val defense: Int = 0
) {
    fun slotItem(slot: String): String = when (slot) {
        "helmet" -> helmet
        "chestplate" -> chestplate
        "leggings" -> leggings
        "boots" -> boots
        else -> ""
    }

    fun slotDurability(slot: String): Int = when (slot) {
        "helmet" -> helmetDurability
        "chestplate" -> chestplateDurability
        "leggings" -> leggingsDurability
        "boots" -> bootsDurability
        else -> 0
    }

    val equippedCount: Int
        get() = listOf(helmet, chestplate, leggings, boots).count { it.isNotBlank() }

    fun summary(): String {
        val parts = mutableListOf<String>()
        if (helmet.isNotBlank()) parts.add("$helmet($helmetDurability)")
        if (chestplate.isNotBlank()) parts.add("$chestplate($chestplateDurability)")
        if (leggings.isNotBlank()) parts.add("$leggings($leggingsDurability)")
        if (boots.isNotBlank()) parts.add("$boots($bootsDurability)")
        return if (parts.isEmpty()) "kosong" else parts.joinToString(", ")
    }
}

data class XpState(
    val xp: Int = 0,
    val level: Int = 1
) {
    val progressToNextLevel: Float
        get() = ((xp % 5).toFloat() / 5f).coerceIn(0f, 1f)
}

data class EnchantEntry(
    val name: String,
    val level: Int
)

data class EnchantmentsState(
    val pickaxe: List<EnchantEntry> = emptyList(),
    val sword: List<EnchantEntry> = emptyList(),
    val armor: List<EnchantEntry> = emptyList()
) {
    val isEmpty: Boolean
        get() = pickaxe.isEmpty() && sword.isEmpty() && armor.isEmpty()

    fun forCategory(category: String): List<EnchantEntry> = when (category) {
        "pickaxe" -> pickaxe
        "sword" -> sword
        "armor" -> armor
        else -> emptyList()
    }

    fun allLabels(): List<String> = buildList {
        pickaxe.forEach { add("Pickaxe: ${it.name} ${it.level}") }
        sword.forEach { add("Sword: ${it.name} ${it.level}") }
        armor.forEach { add("Armor: ${it.name} ${it.level}") }
    }
}

data class VillagerTradeItem(
    val id: String,
    val inputItem: String,
    val inputQty: Int,
    val outputItem: String,
    val outputQty: Int,
    val label: String
)

data class BossState(
    val active: Boolean = false,
    val name: String = "Ender Dragon",
    val hp: Int = 300,
    val maxHp: Int = 300,
    val phase: Int = 1,
    val fireballNote: String = "",
    val defeatedCount: Int = 0
) {
    val ratio: Float
        get() = if (maxHp <= 0) 0f else (hp.toFloat() / maxHp.toFloat()).coerceIn(0f, 1f)
}

object BlockWorldGameHelper {

    const val BLOCK_WORLD_ASSET_URL = "file:///android_asset/games/block_world/index.html"

    fun parseSurvival(stateJson: String): SteveSurvivalState {
        if (stateJson.isBlank()) return SteveSurvivalState()
        return try {
            val steve = JSONObject(stateJson).optJSONObject("steve") ?: return SteveSurvivalState()
            val foodObj = steve.optJSONObject("food")
            SteveSurvivalState(
                health = steve.optInt("health", 20),
                maxHealth = steve.optInt("maxHealth", 20).coerceAtLeast(1),
                hunger = steve.optInt("hunger", 20),
                maxHunger = steve.optInt("maxHunger", 20).coerceAtLeast(1),
                food = FoodInventory(
                    apple = foodObj?.optInt("apple", 0) ?: 0,
                    bread = foodObj?.optInt("bread", 0) ?: 0,
                    rawMeat = foodObj?.optInt("raw_meat", 0) ?: 0,
                    cookedMeat = foodObj?.optInt("cooked_meat", 0) ?: 0,
                    rawFish = foodObj?.optInt("raw_fish", 0) ?: 0,
                    cookedFish = foodObj?.optInt("cooked_fish", 0) ?: 0,
                    carrot = foodObj?.optInt("carrot", 0) ?: 0,
                    potato = foodObj?.optInt("potato", 0) ?: 0
                )
            )
        } catch (_: Throwable) {
            SteveSurvivalState()
        }
    }

    fun parseStations(stateJson: String): StationsState {
        if (stateJson.isBlank()) return StationsState()
        return try {
            val st = JSONObject(stateJson).optJSONObject("stations") ?: return StationsState()
            StationsState(
                nearCraftingTable = st.optBoolean("nearCraftingTable", false),
                nearFurnace = st.optBoolean("nearFurnace", false),
                furnaceDurability = st.optInt("furnaceDurability", 0),
                furnaceMaxDurability = st.optInt("furnaceMaxDurability", 10).coerceAtLeast(1),
                nearEnchantingTable = st.optBoolean("nearEnchantingTable", false),
                nearBrewingStand = st.optBoolean("nearBrewingStand", false),
                nearWater = st.optBoolean("nearWater", false),
                nearFarmland = st.optBoolean("nearFarmland", false),
                nearVillager = st.optBoolean("nearVillager", false),
                villagerName = st.optString("villagerName", ""),
                nearPortal = st.optBoolean("nearPortal", false),
                foodCount = st.optInt("foodCount", 0)
            )
        } catch (_: Throwable) {
            StationsState()
        }
    }

    fun parseActivePotions(stateJson: String): List<PotionEffectState> {
        if (stateJson.isBlank()) return emptyList()
        return try {
            val arr = JSONObject(stateJson).optJSONObject("steve")?.optJSONArray("potions") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val type = o.optString("type", "").trim()
                    if (type.isNotEmpty()) {
                        add(
                            PotionEffectState(
                                type = type,
                                durationSec = o.optInt("duration", 0).coerceAtLeast(0),
                                effect = o.optString("effect", "")
                            )
                        )
                    }
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun parsePotionStock(stateJson: String): Map<String, Int> {
        if (stateJson.isBlank()) return emptyMap()
        return try {
            val obj = JSONObject(stateJson).optJSONObject("steve")?.optJSONObject("potionStock") ?: return emptyMap()
            val out = linkedMapOf<String, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                out[k] = obj.optInt(k, 0)
            }
            out
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    fun parseBrewing(stateJson: String): BrewingProgress {
        if (stateJson.isBlank()) return BrewingProgress()
        return try {
            val br = JSONObject(stateJson).optJSONObject("brewing") ?: return BrewingProgress()
            BrewingProgress(
                active = br.optBoolean("active", false),
                ingredient = br.optString("ingredient", ""),
                output = br.optString("output", ""),
                progress = br.optDouble("progress", 0.0).toFloat().coerceIn(0f, 1f)
            )
        } catch (_: Throwable) {
            BrewingProgress()
        }
    }

    fun parseFishing(stateJson: String): FishingProgress {
        if (stateJson.isBlank()) return FishingProgress()
        return try {
            val root = JSONObject(stateJson)
            val fi = root.optJSONObject("fishing")
            val hasRod = root.optJSONObject("steve")?.optBoolean("fishing_rod", false) ?: false
            FishingProgress(
                active = fi?.optBoolean("active", false) ?: false,
                progress = fi?.optDouble("progress", 0.0)?.toFloat()?.coerceIn(0f, 1f) ?: 0f,
                lastCatch = fi?.optString("lastCatch", "").orEmpty(),
                hasRod = hasRod
            )
        } catch (_: Throwable) {
            FishingProgress()
        }
    }

    fun parseSeeds(stateJson: String): SeedsState {
        if (stateJson.isBlank()) return SeedsState()
        return try {
            val s = JSONObject(stateJson).optJSONObject("steve")?.optJSONObject("seeds") ?: return SeedsState()
            SeedsState(
                wheat = s.optInt("wheat", 0),
                carrot = s.optInt("carrot", 0),
                potato = s.optInt("potato", 0)
            )
        } catch (_: Throwable) {
            SeedsState()
        }
    }

    fun parseCrops(stateJson: String): List<CropState> {
        if (stateJson.isBlank()) return emptyList()
        return try {
            val arr = JSONObject(stateJson).optJSONObject("steve")?.optJSONArray("crops") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val p = o.optJSONArray("pos") ?: continue
                    add(
                        CropState(
                            x = p.optInt(0, 0),
                            y = p.optInt(1, 64),
                            z = p.optInt(2, 0),
                            type = o.optString("type", "wheat"),
                            stage = o.optInt("stage", 0).coerceIn(0, 4),
                            mature = o.optBoolean("mature", false)
                        )
                    )
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun parseRedstone(stateJson: String): RedstoneSummary {
        if (stateJson.isBlank()) return RedstoneSummary()
        return try {
            val root = JSONObject(stateJson)
            val rs = root.optJSONObject("steve")?.optJSONObject("redstone")
                ?: return RedstoneSummary(viewMode = root.optBoolean("redstoneView", false))
            RedstoneSummary(
                wires = rs.optInt("wires", 0),
                pistons = rs.optInt("pistons", 0),
                levers = rs.optInt("levers", 0),
                poweredCount = rs.optInt("poweredCount", 0),
                viewMode = rs.optBoolean("viewMode", root.optBoolean("redstoneView", false))
            )
        } catch (_: Throwable) {
            RedstoneSummary()
        }
    }

    fun parseSmelting(stateJson: String): SmeltingProgress {
        if (stateJson.isBlank()) return SmeltingProgress()
        return try {
            val sm = JSONObject(stateJson).optJSONObject("smelting") ?: return SmeltingProgress()
            SmeltingProgress(
                active = sm.optBoolean("active", false),
                input = sm.optString("input", ""),
                fuel = sm.optString("fuel", ""),
                output = sm.optString("output", ""),
                progress = sm.optDouble("progress", 0.0).toFloat().coerceIn(0f, 1f)
            )
        } catch (_: Throwable) {
            SmeltingProgress()
        }
    }

    fun parseArmor(stateJson: String): ArmorState {
        if (stateJson.isBlank()) return ArmorState()
        return try {
            val steve = JSONObject(stateJson).optJSONObject("steve") ?: return ArmorState()
            val armorObj = steve.optJSONObject("armor")
            val durObj = steve.optJSONObject("armorDurability")
            fun optArmor(key: String): String {
                if (armorObj == null || armorObj.isNull(key)) return ""
                return armorObj.optString(key, "").takeUnless { it == "null" }.orEmpty()
            }
            ArmorState(
                helmet = optArmor("helmet"),
                chestplate = optArmor("chestplate"),
                leggings = optArmor("leggings"),
                boots = optArmor("boots"),
                helmetDurability = durObj?.optInt("helmet", 0) ?: 0,
                chestplateDurability = durObj?.optInt("chestplate", 0) ?: 0,
                leggingsDurability = durObj?.optInt("leggings", 0) ?: 0,
                bootsDurability = durObj?.optInt("boots", 0) ?: 0,
                defense = steve.optInt("defense", 0)
            )
        } catch (_: Throwable) {
            ArmorState()
        }
    }

    fun parseXp(stateJson: String): XpState {
        if (stateJson.isBlank()) return XpState()
        return try {
            val steve = JSONObject(stateJson).optJSONObject("steve") ?: return XpState()
            val xp = steve.optInt("xp", 0).coerceAtLeast(0)
            val level = steve.optInt("level", (xp / 5) + 1).coerceAtLeast(1)
            XpState(xp = xp, level = level)
        } catch (_: Throwable) {
            XpState()
        }
    }

    private fun parseEnchantList(arr: JSONArray?): List<EnchantEntry> {
        if (arr == null) return emptyList()
        val result = mutableListOf<EnchantEntry>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("name", "").trim()
            if (name.isNotEmpty()) {
                result.add(EnchantEntry(name = name, level = obj.optInt("level", 1)))
            }
        }
        return result
    }

    fun parseEnchantments(stateJson: String): EnchantmentsState {
        if (stateJson.isBlank()) return EnchantmentsState()
        return try {
            val ench = JSONObject(stateJson).optJSONObject("steve")?.optJSONObject("enchantments")
                ?: return EnchantmentsState()
            EnchantmentsState(
                pickaxe = parseEnchantList(ench.optJSONArray("pickaxe")),
                sword = parseEnchantList(ench.optJSONArray("sword")),
                armor = parseEnchantList(ench.optJSONArray("armor"))
            )
        } catch (_: Throwable) {
            EnchantmentsState()
        }
    }

    fun parseTrades(stateJson: String): List<VillagerTradeItem> {
        val fallback = listOf(
            VillagerTradeItem("wood_emerald", "wood", 10, "emerald", 1, "10 wood → 1 emerald"),
            VillagerTradeItem("emerald_bread", "emerald", 1, "bread", 3, "1 emerald → 3 bread"),
            VillagerTradeItem("iron_emerald", "iron_ingot", 5, "emerald", 1, "5 iron_ingot → 1 emerald"),
            VillagerTradeItem("emerald_pickaxe", "emerald", 1, "iron_pickaxe", 1, "1 emerald → 1 iron_pickaxe"),
            VillagerTradeItem("stone_emerald", "stone", 20, "emerald", 1, "20 stone → 1 emerald")
        )
        if (stateJson.isBlank()) return fallback
        return try {
            val arr = JSONObject(stateJson).optJSONArray("trades") ?: return fallback
            val out = mutableListOf<VillagerTradeItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                out.add(
                    VillagerTradeItem(
                        id = obj.optString("id", "trade_$i"),
                        inputItem = obj.optString("inputItem", ""),
                        inputQty = obj.optInt("inputQty", 1),
                        outputItem = obj.optString("outputItem", ""),
                        outputQty = obj.optInt("outputQty", 1),
                        label = obj.optString("label", "")
                    )
                )
            }
            if (out.isEmpty()) fallback else out
        } catch (_: Throwable) {
            fallback
        }
    }

    fun parseBoss(stateJson: String): BossState {
        if (stateJson.isBlank()) return BossState()
        return try {
            val root = JSONObject(stateJson)
            val boss = root.optJSONObject("boss") ?: return BossState(active = root.optBoolean("boss_active", false))
            BossState(
                active = boss.optBoolean("active", root.optBoolean("boss_active", false)),
                name = boss.optString("name", "Ender Dragon"),
                hp = boss.optInt("hp", 300).coerceAtLeast(0),
                maxHp = boss.optInt("maxHp", 300).coerceAtLeast(1),
                phase = boss.optInt("phase", 1).coerceIn(1, 2),
                fireballNote = boss.optString("fireballNote", ""),
                defeatedCount = boss.optInt("defeatedCount", 0)
            )
        } catch (_: Throwable) {
            BossState()
        }
    }

    fun parseInventoryMap(stateJson: String): Map<String, Int> {
        if (stateJson.isBlank()) return emptyMap()
        return try {
            val inv = JSONObject(stateJson).optJSONObject("steve")?.optJSONObject("inventory")
                ?: return emptyMap()
            val result = linkedMapOf<String, Int>()
            val keys = inv.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                result[key] = inv.optInt(key, 0)
            }
            result
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    private fun parseSingleTool(obj: JSONObject?): ToolStatus? {
        if (obj == null) return null
        val tier = obj.optString("tier", "").ifBlank { return null }
        val maxD = obj.optInt("maxDurability", 60).coerceAtLeast(1)
        val dur = obj.optInt("durability", maxD).coerceIn(0, maxD)
        return ToolStatus(tier = tier, durability = dur, maxDurability = maxD)
    }

    fun parseTools(stateJson: String): SteveToolsState {
        if (stateJson.isBlank()) return SteveToolsState(pickaxe = null, axe = null)
        return try {
            val tools = JSONObject(stateJson).optJSONObject("steve")?.optJSONObject("tools")
            SteveToolsState(
                pickaxe = if (tools != null && !tools.isNull("pickaxe")) parseSingleTool(tools.optJSONObject("pickaxe")) else null,
                axe = if (tools != null && !tools.isNull("axe")) parseSingleTool(tools.optJSONObject("axe")) else null,
                hoe = if (tools != null && !tools.isNull("hoe")) parseSingleTool(tools.optJSONObject("hoe")) else null
            )
        } catch (_: Throwable) {
            SteveToolsState(pickaxe = null, axe = null)
        }
    }

    fun parseMiningProgress(stateJson: String): MiningProgress {
        if (stateJson.isBlank()) {
            return MiningProgress(active = false, blockType = "", progress = 0f, toolUsed = "")
        }
        return try {
            val mining = JSONObject(stateJson).optJSONObject("mining")
                ?: return MiningProgress(active = false, blockType = "", progress = 0f, toolUsed = "")
            MiningProgress(
                active = mining.optBoolean("active", false),
                blockType = mining.optString("blockType", ""),
                progress = mining.optDouble("progress", 0.0).toFloat().coerceIn(0f, 1f),
                toolUsed = mining.optString("toolUsed", "hand")
            )
        } catch (_: Throwable) {
            MiningProgress(active = false, blockType = "", progress = 0f, toolUsed = "")
        }
    }

    fun parseDropCount(stateJson: String): Int {
        if (stateJson.isBlank()) return 0
        return try {
            JSONObject(stateJson).optJSONArray("drop_items")?.length() ?: 0
        } catch (_: Throwable) {
            0
        }
    }

    fun parseMapSummary(stateJson: String): BlockWorldMapSummary {
        if (stateJson.isBlank()) {
            return BlockWorldMapSummary(
                mapSizeLabel = "64×64×32",
                biome = "plains",
                villageLabel = "Desa: memuat...",
                cavesLabel = "Gua: memuat...",
                fps = 0
            )
        }
        return try {
            val root = JSONObject(stateJson)
            val ws = root.optJSONArray("world_size")
            val sizeLabel = if (ws != null && ws.length() >= 3) {
                "${ws.optInt(0, 64)}×${ws.optInt(2, 64)}×${ws.optInt(1, 32)}"
            } else {
                "64×64×32"
            }
            val biome = root.optString(
                "biome",
                root.optJSONObject("world")?.optString("biome", "plains") ?: "plains"
            ).ifBlank { "plains" }
            val fps = root.optJSONObject("world")?.optInt("fps", 0) ?: 0

            val village = root.optJSONObject("village")
            val villageLabel = if (village != null) {
                val houses = village.optInt("houses", 0)
                val posArr = village.optJSONArray("pos")
                val posStr = if (posArr != null && posArr.length() >= 3) {
                    "(${posArr.optInt(0)},${posArr.optInt(1)},${posArr.optInt(2)})"
                } else {
                    "(?,64,?)"
                }
                "Desa: $houses rumah di $posStr"
            } else {
                "Desa: tidak tersedia"
            }

            val caves = root.optJSONArray("caves")
            val caveCount = caves?.length() ?: 0
            val cavesLabel = if (caveCount > 0) {
                "Gua: $caveCount gua bawah tanah"
            } else {
                "Gua: tidak ada"
            }

            BlockWorldMapSummary(
                mapSizeLabel = sizeLabel,
                biome = biome,
                villageLabel = villageLabel,
                cavesLabel = cavesLabel,
                fps = fps
            )
        } catch (_: Throwable) {
            BlockWorldMapSummary(
                mapSizeLabel = "64×64×32",
                biome = "plains",
                villageLabel = "Desa: -",
                cavesLabel = "Gua: -",
                fps = 0
            )
        }
    }

    fun formatStateSummary(stateJson: String): String {
        if (stateJson.isBlank()) {
            return "Steve: menunggu koneksi dunia..."
        }
        return try {
            val root = JSONObject(stateJson)
            val steve = root.optJSONObject("steve") ?: return "Steve: status tidak terbaca"
            val pos = steve.optJSONObject("pos")
            val posStr = if (pos != null) {
                "(${pos.optInt("x")},${pos.optInt("y")},${pos.optInt("z")})"
            } else {
                "(?,?,?)"
            }
            val health = steve.optInt("health", 20)
            val maxHealth = steve.optInt("maxHealth", 20)
            val hunger = steve.optInt("hunger", 20)
            val maxHunger = steve.optInt("maxHunger", 20)
            val inv = steve.optJSONObject("inventory")
            val invItems = mutableListOf<String>()
            if (inv != null) {
                val keys = inv.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val count = inv.optInt(key, 0)
                    if (count > 0) {
                        invItems.add("$key:$count")
                    }
                }
            }
            val invStr = if (invItems.isEmpty()) "{}" else "{${invItems.joinToString(", ")}}"
            val xp = steve.optInt("xp", 0)
            val def = steve.optInt("defense", 0)
            val bossActive = root.optBoolean("boss_active", false)
            val bossSuffix = if (bossActive) ", BOSS AKTIF" else ""
            "Steve: pos $posStr, HP $health/$maxHealth, Hunger $hunger/$maxHunger, XP $xp, DEF $def$bossSuffix, inv $invStr"
        } catch (_: Throwable) {
            "Steve: memproses state..."
        }
    }

    fun formatWorldStateForPrompt(stateJson: String): String {
        if (stateJson.isBlank()) return "=== WORLD STATE ===\nMenunggu data dunia...\n=== END ==="
        return try {
            val root = JSONObject(stateJson)
            val biome = root.optString(
                "biome",
                root.optJSONObject("world")?.optString("biome", "plains") ?: "plains"
            )
            val steveLine = formatStateSummary(stateJson)
            val tools = parseTools(stateJson)
            val pickStr = tools.pickaxe?.let { "${it.tier} (durability ${it.durability}/${it.maxDurability})" } ?: "kosong"
            val axeStr = tools.axe?.let { "${it.tier} (durability ${it.durability}/${it.maxDurability})" } ?: "kosong"
            val survival = parseSurvival(stateJson)
            val stations = parseStations(stateJson)
            val foodStr = "apple:${survival.food.apple}, bread:${survival.food.bread}, raw_meat:${survival.food.rawMeat}, cooked_meat:${survival.food.cookedMeat}"

            val nearbyBlocks = root.optJSONArray("nearby_blocks") ?: JSONArray()
            val blocksList = mutableListOf<String>()
            for (i in 0 until minOf(nearbyBlocks.length(), 10)) {
                val b = nearbyBlocks.optJSONObject(i) ?: continue
                val p = b.optJSONObject("pos") ?: continue
                blocksList.add("${b.optString("type", "?")} (${p.optInt("x")},${p.optInt("y")},${p.optInt("z")})")
            }

            val nearbyEntities = root.optJSONArray("nearby_entities")
                ?: root.optJSONArray("entities")
                ?: JSONArray()
            val entitiesList = mutableListOf<String>()
            for (i in 0 until minOf(nearbyEntities.length(), 8)) {
                val e = nearbyEntities.optJSONObject(i) ?: continue
                val p = e.optJSONObject("pos") ?: continue
                val type = e.optString("type", "entity")
                val hp = if (type.equals("zombie", ignoreCase = true)) " HP ${e.optInt("health", 16)}" else ""
                entitiesList.add("$type (${p.optInt("x")},${p.optInt("y")},${p.optInt("z")})$hp")
            }

            val village = root.optJSONObject("village")
            val villageLine = if (village != null) {
                val p = village.optJSONArray("pos")
                val posStr = if (p != null && p.length() >= 3) "(${p.optInt(0)},${p.optInt(1)},${p.optInt(2)})" else "(?)"
                "Desa: $posStr — ${village.optInt("houses", 0)} rumah"
            } else {
                "Desa: -"
            }

            val caves = root.optJSONArray("caves")
            val caveLines = mutableListOf<String>()
            if (caves != null) {
                for (i in 0 until minOf(caves.length(), 3)) {
                    val c = caves.optJSONObject(i) ?: continue
                    val p = c.optJSONArray("pos")
                    val posStr = if (p != null && p.length() >= 3) "(${p.optInt(0)},${p.optInt(1)},${p.optInt(2)})" else "(?)"
                    val ores = c.optString("ores", "iron ore")
                    caveLines.add("Gua: $posStr — ada $ores")
                }
            }

            val armor = parseArmor(stateJson)
            val xpState = parseXp(stateJson)
            val enchants = parseEnchantments(stateJson)
            val boss = parseBoss(stateJson)
            val enchantListStr = enchants.allLabels().let { if (it.isEmpty()) "-" else it.joinToString(", ") }

            val potions = parseActivePotions(stateJson)
            val potionsStr = if (potions.isEmpty()) "[]" else potions.joinToString(", ", "[", "]") { "{type:${it.type},dur:${it.durationSec}s}" }
            val redstone = parseRedstone(stateJson)
            val crops = parseCrops(stateJson)
            val cropsStr = if (crops.isEmpty()) "[]" else crops.take(5).joinToString(", ", "[", "]") { "{pos:[${it.x},${it.y},${it.z}],type:${it.type},stage:${it.stage}}" }
            val fishing = parseFishing(stateJson)

            buildString {
                appendLine("=== WORLD STATE ===")
                appendLine("Biome: $biome")
                appendLine(steveLine)
                appendLine("XP: ${xpState.xp} (Lv.${xpState.level}) | Armor: ${armor.summary()} (DEF ${armor.defense})")
                appendLine("Enchantment aktif: $enchantListStr")
                appendLine("potions: $potionsStr")
                appendLine("redstone: {wires: ${redstone.wires}, pistons: ${redstone.pistons}, levers: ${redstone.levers}, on: ${redstone.poweredCount}}")
                appendLine("crops: $cropsStr")
                appendLine("fishing_rod: ${fishing.hasRod} | nearWater: ${stations.nearWater}")
                appendLine("Tools: pickaxe $pickStr, axe $axeStr")
                appendLine("Makanan: {$foodStr}")
                appendLine(
                    "Stasiun dekat: crafting_table=${if (stations.nearCraftingTable) "YA" else "TIDAK"}, " +
                        "furnace=${if (stations.nearFurnace) "YA (${stations.furnaceDurability}/${stations.furnaceMaxDurability})" else "TIDAK"}, " +
                        "enchanting_table=${if (stations.nearEnchantingTable) "YA" else "TIDAK"}, " +
                        "brewing_stand=${if (stations.nearBrewingStand) "YA" else "TIDAK"}, " +
                        "farmland=${if (stations.nearFarmland) "YA" else "TIDAK"}, " +
                        "villager=${if (stations.nearVillager) "YA (${stations.villagerName})" else "TIDAK"}, " +
                        "portal=${if (stations.nearPortal) "YA" else "TIDAK"}"
                )
                if (boss.active) {
                    appendLine("BOSS AKTIF: ${boss.name} HP ${boss.hp}/${boss.maxHp} (Fase ${boss.phase}) — ${boss.fireballNote}")
                } else {
                    appendLine("Boss aktif: TIDAK (defeated: ${boss.defeatedCount})")
                }
                appendLine("Blok terdekat: ${if (blocksList.isEmpty()) "-" else blocksList.joinToString(", ")}")
                appendLine("Entitas terdekat: ${if (entitiesList.isEmpty()) "-" else entitiesList.joinToString(", ")}")
                appendLine(villageLine)
                if (caveLines.isEmpty()) {
                    appendLine("Gua: -")
                } else {
                    caveLines.forEach { appendLine(it) }
                }
                append("=== END ===")
            }
        } catch (_: Throwable) {
            formatPromptContext(stateJson)
        }
    }

    fun formatPromptContext(stateJson: String): String {
        if (stateJson.isBlank()) return "{}"
        return try {
            val root = JSONObject(stateJson)
            val compact = JSONObject()
            compact.put("biome", root.optString("biome", "plains"))
            compact.put("steve", root.optJSONObject("steve") ?: JSONObject())
            val nearby = root.optJSONArray("nearby_blocks") ?: JSONArray()
            val cappedNearby = JSONArray()
            val limit = minOf(nearby.length(), 12)
            for (i in 0 until limit) {
                cappedNearby.put(nearby.get(i))
            }
            compact.put("nearby_blocks", cappedNearby)
            val entities = root.optJSONArray("nearby_entities") ?: root.optJSONArray("entities")
            if (entities != null && entities.length() > 0) {
                compact.put("nearby_entities", entities)
            }
            root.optJSONObject("village")?.let { compact.put("village", it) }
            root.optJSONArray("caves")?.let { compact.put("caves", it) }
            compact.toString()
        } catch (_: Throwable) {
            stateJson.take(1500)
        }
    }

    fun formatDecisionLog(decisionJson: String): String {
        if (decisionJson.isBlank()) return "AI: menunggu keputusan..."
        return try {
            val obj = JSONObject(decisionJson)
            val action = obj.optString("action", "wait")
            val pos = obj.optJSONObject("pos")
            val targetDetail = when {
                pos != null -> " (${pos.optInt("x")},${pos.optInt("y")},${pos.optInt("z")})"
                obj.has("skill_id") -> " ${obj.optString("skill_id")}"
                obj.has("block") -> " ${obj.optString("block")}"
                obj.has("item") -> " ${obj.optString("item")}"
                obj.has("target") -> " ${obj.optString("target")}"
                else -> ""
            }
            val reason = obj.optString("reason", "").trim()
            if (reason.isNotEmpty()) {
                "AI: $action$targetDetail — $reason"
            } else {
                "AI: $action$targetDetail"
            }
        } catch (_: Throwable) {
            "AI: ${decisionJson.take(100)}"
        }
    }

    fun extractDecisionJson(rawResponse: String): String {
        val cleaned = rawResponse
            .replace(Regex("""\[THINK][\s\S]*?\[/THINK]""", RegexOption.IGNORE_CASE), "")
            .replace("```json", "")
            .replace("```", "")
            .trim()

        val candidates = mutableListOf<String>()
        var depth = 0
        var startIdx = -1
        var inString = false
        var escaped = false

        for (i in cleaned.indices) {
            val ch = cleaned[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inString) {
                escaped = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (ch == '{') {
                    if (depth == 0) startIdx = i
                    depth++
                } else if (ch == '}') {
                    if (depth > 0) {
                        depth--
                        if (depth == 0 && startIdx >= 0) {
                            candidates.add(cleaned.substring(startIdx, i + 1))
                            startIdx = -1
                        }
                    }
                }
            }
        }

        for (candidate in candidates) {
            try {
                val obj = JSONObject(candidate)
                if (obj.has("action")) {
                    return obj.toString()
                }
            } catch (_: Throwable) {
                // Continue trying next JSON block
            }
        }

        return JSONObject().apply {
            put("action", "wait")
            put("reason", "Menunggu respons JSON valid dari AI")
        }.toString()
    }

    fun isTaskCompleted(decisionJson: String): Boolean {
        return try {
            val obj = JSONObject(decisionJson)
            obj.optBoolean("completed", false) ||
                obj.optString("action", "").equals("done", ignoreCase = true)
        } catch (_: Throwable) {
            false
        }
    }

    /** Keterangan untuk log: AI mana yang akan dipakai oleh generateDecisionWithAi. */
    fun sumberAi(context: Context, preferCloudAi: Boolean?): String {
        val settings = SettingsRepository.load(context)
        val hasLocal = LlamaNativeBridge.isNativeLibLoaded && ModelHandleHolder.handle != 0L
        val hasCloud = settings.openRouterApiKey.isNotBlank()
        val cloud = "OpenRouter (${settings.openRouterModel})"
        return when {
            preferCloudAi == true -> if (hasCloud) cloud else "tidak ada (API key OpenRouter kosong)"
            hasLocal -> "LLM lokal"
            preferCloudAi == null && hasCloud -> cloud
            hasCloud -> cloud
            else -> "tidak ada (muat model lokal atau isi API key)"
        }
    }

    suspend fun generateDecisionWithAi(
        context: Context,
        systemPrompt: String,
        userPrompt: String,
        preferCloudAi: Boolean? = null,
        maksToken: Int? = null            // isi untuk jawaban panjang, misalnya denah rumah
    ): String {
        val settings = SettingsRepository.load(context)
        val hasLocal = LlamaNativeBridge.isNativeLibLoaded && ModelHandleHolder.handle != 0L
        val hasCloud = settings.openRouterApiKey.isNotBlank()

        val useCloud = when (preferCloudAi) {
            true -> true
            false -> false
            null -> !hasLocal && hasCloud
        }

        if (useCloud) {
            if (!hasCloud) {
                throw IllegalStateException("API Key OpenRouter belum diatur dan model AI Lokal belum dimuat.")
            }
            return OpenRouterRepository.generate(
                prompt = userPrompt,
                apiKey = settings.openRouterApiKey,
                model = settings.openRouterModel,
                systemPrompt = systemPrompt
            )
        }

        val handle = ModelHandleHolder.handle
        if (!LlamaNativeBridge.isNativeLibLoaded || handle == 0L) {
            if (hasCloud) {
                return OpenRouterRepository.generate(
                    prompt = userPrompt,
                    apiKey = settings.openRouterApiKey,
                    model = settings.openRouterModel,
                    systemPrompt = systemPrompt
                )
            }
            throw IllegalStateException("Muat model AI Lokal (.gguf) di Pengaturan Model atau isi API Key OpenRouter.")
        }

        return ModelHandleHolder.inferenceMutex.withLock {
            withContext(Dispatchers.IO) {
                val formattedPrompt = ChatTemplate.applyChatML(
                    template = settings.chatmlTemplate,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt
                )
                LlamaNativeBridge.nativeGenerate(
                    handle = handle,
                    prompt = formattedPrompt,
                    maxTokens = maksToken ?: minOf(settings.maxTokens, 256).coerceAtLeast(96),
                    temperature = if (maksToken != null) 0.7f else settings.temperature.coerceAtMost(0.4f),
                    topK = settings.topK
                ).trim()
            }
        }
    }
}
