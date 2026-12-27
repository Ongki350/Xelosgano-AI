package com.example.ai.minecraft

import org.json.JSONArray
import org.json.JSONObject

/**
 * Definisi blok relatif untuk Procedural Custom Build (dipakai bersama MCPE 0.6.1 & 0.9.0).
 */
data class CustomBlock(
    val dx: Int,
    val dy: Int,
    val dz: Int,
    val item: Int,
    val meta: Int = 0,
    val face: Int = 1
)

/**
 * Denah bangunan custom yang dihasilkan AI Observer atau input manual user.
 */
data class CustomBlueprint(
    val name: String,
    val origin: String,
    val steps: List<CustomBlock>
)

object CustomBlueprintParser {
    const val MAX_STEPS = 200
    const val ITEM_BATU = 4
    const val ITEM_PAPAN = 5
    const val ITEM_KACA = 20
    const val ITEM_OBOR = 50
    const val ITEM_PINTU = 324

    val KNOWN_ITEMS = setOf(
        1, 2, 3, ITEM_BATU, ITEM_PAPAN,
        12, 13, 14, 15, 16, 17, 18, ITEM_KACA, 21, 24,
        35, 44, 45, 49, ITEM_OBOR, 56, 73, 85, 87, 88, 89, 98,
        129, 153, 155, 156, ITEM_PINTU
    )
    // Tidak ada di MCPE 0.9.0 alpha build 8
    val REJECTED_ITEMS_090 = mapOf(
        159 to "terracotta/hardened clay",
        251 to "concrete"
    )

    /**
     * Parse JSON dari AI Observer:
     * {
     *   "action": "build_custom",
     *   "name": "nama_bangunan",
     *   "origin": "auto" | {"x":105,"y":79,"z":87},
     *   "steps": [{"dx":0,"dy":0,"dz":0,"item":4,"face":1}, ...]
     * }
     * Return null jika invalid, steps kosong, atau > MAX_STEPS.
     */
    fun parse(
        json: JSONObject,
        onWarning: ((String) -> Unit)? = null
    ): CustomBlueprint? {
        val rawName = json.optString("name", "custom").trim().ifBlank { "custom" }
        val name = rawName.take(40)
        val origin = json.opt("origin")?.let {
            when (it) {
                is String -> it.trim().ifBlank { "auto" }
                is JSONObject -> "${it.optInt("x")},${it.optInt("y")},${it.optInt("z")}"
                else -> "auto"
            }
        } ?: "auto"
        val stepsArr = json.optJSONArray("steps") ?: return null
        if (stepsArr.length() == 0 || stepsArr.length() > MAX_STEPS) return null

        val unknownItems = linkedSetOf<Int>()
        val rejectedItems = linkedSetOf<Int>()
        val steps = mutableListOf<CustomBlock>()
        for (i in 0 until stepsArr.length()) {
            val o = stepsArr.optJSONObject(i) ?: continue
            val dx = o.optInt("dx", Int.MIN_VALUE)
            val dy = o.optInt("dy", Int.MIN_VALUE)
            val dz = o.optInt("dz", Int.MIN_VALUE)
            val item = o.optInt("item", ITEM_BATU)
            val meta = o.optInt("meta", 0)
            val face = o.optInt("face", 1).coerceIn(0, 5)
            if (dx == Int.MIN_VALUE || dy == Int.MIN_VALUE || dz == Int.MIN_VALUE) continue
            if (dx !in -32..32 || dy !in 0..32 || dz !in -32..32) continue
            if (meta !in 0..15) continue
            if (item in REJECTED_ITEMS_090) {
                rejectedItems.add(item)
                continue
            }
            if (item !in 1..255 && item != ITEM_PINTU) {
                unknownItems.add(item)
                continue
            }
            if (item !in KNOWN_ITEMS) {
                unknownItems.add(item)
            }
            steps.add(CustomBlock(dx, dy, dz, item, meta, face))
        }
        if (rejectedItems.isNotEmpty()) {
            val detail = rejectedItems.joinToString(", ") { "$it (${REJECTED_ITEMS_090[it]})" }
            onWarning?.invoke(
                "Peringatan custom build '$name': blok tidak tersedia di MCPE 0.9.0 ditolak ($detail)"
            )
        }
        if (steps.isEmpty()) return null
        if (unknownItems.isNotEmpty()) {
            onWarning?.invoke(
                "Peringatan custom build '$name': item non-standar terdeteksi (${unknownItems.joinToString(",")}) — tetap dicoba"
            )
        }
        return CustomBlueprint(name, origin, steps)
    }

    /**
     * Helper untuk input manual dari dialog UI (menerima objek JSON penuh maupun array steps langsung).
     */
    fun parseManualInput(
        nameInput: String,
        jsonText: String,
        onWarning: ((String) -> Unit)? = null
    ): CustomBlueprint? {
        val trimmed = jsonText.trim()
        if (trimmed.isEmpty()) return null
        val fallbackName = nameInput.trim().ifBlank { "custom" }.take(40)
        return runCatching {
            val obj = if (trimmed.startsWith("[")) {
                JSONObject()
                    .put("name", fallbackName)
                    .put("origin", "auto")
                    .put("steps", JSONArray(trimmed))
            } else {
                JSONObject(trimmed).apply {
                    if (!has("name") || optString("name").isBlank()) {
                        put("name", fallbackName)
                    }
                }
            }
            parse(obj, onWarning)
        }.getOrNull()
    }

    /**
     * Parse format origin "x,y,z" -> Triple(x, y, z) atau null jika "auto" / tidak valid.
     */
    fun parseOriginCoords(origin: String): Triple<Int, Int, Int>? {
        val trimmed = origin.trim()
        if (trimmed.equals("auto", ignoreCase = true) || trimmed.isEmpty()) return null
        val parts = trimmed.split(",").map { it.trim().toIntOrNull() }
        if (parts.size != 3) return null
        val x = parts[0] ?: return null
        val y = parts[1] ?: return null
        val z = parts[2] ?: return null
        return Triple(x, y, z)
    }

    fun describeForPrompt(): String = """
Format build_custom:
{"action":"build_custom","name":"...","origin":"auto","reason":"...","steps":[
  {"dx":0,"dy":0,"dz":0,"item":4,"meta":0,"face":1},
  {"dx":1,"dy":0,"dz":0,"item":4,"meta":0,"face":1}
]}
- dx,dy,dz = offset relatif dari origin (blok). dy = 0 artinya di lantai kaki bot, dy = 1 satu blok di atasnya.
- Batas offset: dx in -32..32, dy in 0..32, dz in -32..32.
- meta: variasi blok 0..15 (default 0).
- face: 1 = atas (default), 2..5 = samping (2=z-, 3=z+, 4=x-, 5=x+).
- origin "auto" = 4 blok di belakang bot menghadap pemain.
- MAKS 200 blok per build_custom. Jika lebih, pecah jadi beberapa build_custom bertahap.
""".trimIndent()
}
