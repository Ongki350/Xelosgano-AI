package com.example.ai

import android.content.Context
import org.json.JSONObject

data class BlueprintMaterialItem(
    val blockName: String,
    val count: Int
)

data class BlueprintMeta(
    val name: String,
    val displayName: String,
    val category: String,
    val description: String,
    val width: Int,
    val height: Int,
    val depth: Int,
    val offset: Int,
    val totalBlocks: Int,
    val materials: List<BlueprintMaterialItem>,
    val assetFile: String
) {
    fun rotatedFootprint(rotationDeg: Int): Pair<Int, Int> {
        val norm = ((rotationDeg % 360) + 360) % 360
        return if (norm == 90 || norm == 270) depth to width else width to depth
    }

    val sizeLabel: String get() = "${width}×${height}×${depth}"
}

object BlockWorldBlueprintRepository {

    private const val ASSETS_DIR = "games/block_world/blueprints"

    private val cachedList = mutableListOf<BlueprintMeta>()

    private fun prettifyName(raw: String): String {
        return raw
            .replace(Regex("([a-z])([A-Z])"), "$1 $2")
            .replace('_', ' ')
            .split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }
    }

    private fun inferCategory(name: String): String {
        val lower = name.lowercase()
        return when {
            lower.contains("house") || lower.contains("shelter") || lower.contains("church") -> "Rumah"
            lower.contains("tower") || lower.contains("wall") || lower.contains("lighthouse") -> "Menara & Benteng"
            lower.contains("farm") || lower.contains("hut") -> "Pertanian"
            else -> "Utilitas"
        }
    }

    fun getAllBlueprints(context: Context): List<BlueprintMeta> {
        synchronized(cachedList) {
            if (cachedList.isNotEmpty()) return cachedList.toList()
        }
        val files = runCatching {
            context.assets.list(ASSETS_DIR)
                ?.filter { it.endsWith(".json", ignoreCase = true) }
                ?.sorted()
                ?: emptyList()
        }.getOrElse { emptyList() }

        val parsed = files.mapNotNull { file ->
            runCatching {
                val jsonText = context.assets.open("$ASSETS_DIR/$file")
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                parseMeta(file, jsonText)
            }.getOrNull()
        }.sortedBy { it.displayName }

        synchronized(cachedList) {
            cachedList.clear()
            cachedList.addAll(parsed)
        }
        return parsed
    }

    fun readRawBlueprintJson(context: Context, assetFile: String): String? {
        return runCatching {
            context.assets.open("$ASSETS_DIR/$assetFile")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
        }.getOrNull()
    }

    private fun parseMeta(file: String, jsonText: String): BlueprintMeta {
        val obj = JSONObject(jsonText)
        val name = obj.optString("name", file.removeSuffix(".json"))
        val rawDesc = obj.optString("description", "").trim()
        val offset = obj.optInt("offset", 0)
        val blocksArr = obj.optJSONArray("blocks")

        val height = blocksArr?.length() ?: 0
        var depth = 0
        var width = 0
        val counts = linkedMapOf<String, Int>()
        var total = 0

        if (blocksArr != null) {
            for (y in 0 until height) {
                val layer = blocksArr.optJSONArray(y) ?: continue
                if (layer.length() > depth) depth = layer.length()
                for (z in 0 until layer.length()) {
                    val row = layer.optJSONArray(z) ?: continue
                    if (row.length() > width) width = row.length()
                    for (x in 0 until row.length()) {
                        val b = row.optString(x, "").trim()
                        if (b.isNotEmpty() && b != "air") {
                            counts[b] = (counts[b] ?: 0) + 1
                            total++
                        }
                    }
                }
            }
        }

        val sortedMaterials = counts.entries
            .sortedByDescending { it.value }
            .map { BlueprintMaterialItem(it.key, it.value) }

        val desc = rawDesc.ifBlank {
            "Struktur ${width}×${height}×${depth} (${total} blok)"
        }

        return BlueprintMeta(
            name = name,
            displayName = prettifyName(name),
            category = inferCategory(name),
            description = desc,
            width = width,
            height = height,
            depth = depth,
            offset = offset,
            totalBlocks = total,
            materials = sortedMaterials,
            assetFile = file
        )
    }

    fun blockColorHex(blockName: String): Long {
        return when (blockName.lowercase()) {
            "grass", "grass_block" -> 0xFF4CAF50
            "dirt" -> 0xFF8D5524
            "stone", "smooth_stone" -> 0xFFB0B5BA
            "cobblestone" -> 0xFF8C9299
            "mossy_cobblestone" -> 0xFF6F8B67
            "stone_bricks" -> 0xFF9AA0A6
            "cobblestone_slab", "cobblestone_stairs" -> 0xFF7B8288
            "birch_stairs" -> 0xFFD9C79E
            "wood", "log" -> 0xFF6D4C41
            "planks" -> 0xFFA16A3D
            "oak_fence" -> 0xFFB0804F
            "ladder" -> 0xFF9E6B3B
            "bookshelf" -> 0xFF8B5A2B
            "composter", "spruce_trapdoor" -> 0xFF5C381F
            "door" -> 0xFF6F4321
            "glass", "glass_pane" -> 0xFF93D5F0
            "torch" -> 0xFFFFC107
            "bed" -> 0xFFD32F2F
            "chest" -> 0xFFB8860B
            "furnace" -> 0xFF5C6470
            "crafting_table" -> 0xFF9C6230
            "brewing_stand" -> 0xFFA855F7
            "farmland" -> 0xFF5C3A21
            "carrots", "carrot" -> 0xFFF97316
            else -> 0xFF7F8C8D
        }
    }

    fun inventoryCountForBlock(inventory: Map<String, Int>, blockName: String): Int {
        val direct = inventory[blockName] ?: 0
        if (direct > 0) return direct
        return when (blockName) {
            "grass_block" -> inventory["grass"] ?: 0
            "log" -> inventory["wood"] ?: 0
            "carrots" -> inventory["carrot"] ?: 0
            "cobblestone", "stone_bricks", "smooth_stone", "mossy_cobblestone" -> inventory["stone"] ?: 0
            else -> 0
        }
    }
}
