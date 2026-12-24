package com.example.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class MemoryEntry(
    val id: String,
    val type: String,
    val key: String,
    val value: String,
    val createdAt: Long,
    val updatedAt: Long,
    val importance: Float = 0.5f,
    val tags: List<String> = emptyList()
)

object AgentMemoryRepository {
    private const val FILE_NAME = "agent_memory.json"
    private const val EXTERNAL_DIR_PATH = "/sdcard/Xelosgano"
    private const val MAX_ENTRIES = 500
    private val lock = Any()

    fun remember(
        context: Context,
        type: String,
        key: String,
        value: String,
        importance: Float = 0.5f,
        tags: List<String> = emptyList()
    ): MemoryEntry {
        val cleanKey = key.trim()
        val cleanValue = value.trim()
        val cleanType = type.trim().ifBlank { "fact" }
        val boundedImportance = importance.coerceIn(0.0f, 1.0f)
        val cleanTags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val now = System.currentTimeMillis()

        synchronized(lock) {
            val entries = loadEntriesLocked(context).toMutableList()
            val existingIdx = entries.indexOfFirst { it.key.equals(cleanKey, ignoreCase = true) }

            val savedEntry = if (existingIdx >= 0) {
                val existing = entries[existingIdx]
                val mergedTags = if (cleanTags.isNotEmpty()) {
                    (existing.tags + cleanTags).distinct()
                } else {
                    existing.tags
                }
                val updated = existing.copy(
                    type = cleanType,
                    key = cleanKey,
                    value = cleanValue,
                    updatedAt = now,
                    importance = maxOf(existing.importance, boundedImportance),
                    tags = mergedTags
                )
                entries[existingIdx] = updated
                updated
            } else {
                val created = MemoryEntry(
                    id = UUID.randomUUID().toString(),
                    type = cleanType,
                    key = cleanKey,
                    value = cleanValue,
                    createdAt = now,
                    updatedAt = now,
                    importance = boundedImportance,
                    tags = cleanTags
                )
                entries.add(created)
                created
            }

            val pruned = pruneToMaxEntries(entries)
            saveEntriesLocked(context, pruned)
            return savedEntry
        }
    }

    fun recall(context: Context, key: String): MemoryEntry? {
        val cleanKey = key.trim()
        if (cleanKey.isEmpty()) return null
        synchronized(lock) {
            return loadEntriesLocked(context)
                .firstOrNull { it.key.equals(cleanKey, ignoreCase = true) }
        }
    }

    fun search(context: Context, query: String, limit: Int = 10): List<MemoryEntry> {
        val cleanQuery = query.trim()
        val safeLimit = limit.coerceAtLeast(1)
        synchronized(lock) {
            val entries = loadEntriesLocked(context)
            if (entries.isEmpty()) return emptyList()
            if (cleanQuery.isEmpty()) {
                return entries
                    .sortedWith(compareByDescending<MemoryEntry> { it.importance }.thenByDescending { it.updatedAt })
                    .take(safeLimit)
            }

            val lowerQuery = cleanQuery.lowercase()
            val queryTokens = lowerQuery
                .split(Regex("""[\s,.;:!?()\[\]{}"'/\\-]+"""))
                .filter { it.length >= 2 }
                .distinct()

            return entries.mapNotNull { entry ->
                val score = scoreEntry(entry, lowerQuery, queryTokens)
                if (score > 0.0) entry to score else null
            }
                .sortedWith(
                    compareByDescending<Pair<MemoryEntry, Double>> { it.second }
                        .thenByDescending { it.first.importance }
                        .thenByDescending { it.first.updatedAt }
                )
                .take(safeLimit)
                .map { it.first }
        }
    }

    fun getRelevantForPrompt(context: Context, query: String, maxChars: Int = 1500): String {
        val safeMaxChars = maxChars.coerceAtLeast(200)
        synchronized(lock) {
            val all = loadEntriesLocked(context)
            if (all.isEmpty()) return ""

            val matched = if (query.isNotBlank()) {
                val lowerQuery = query.trim().lowercase()
                val tokens = lowerQuery
                    .split(Regex("""[\s,.;:!?()\[\]{}"'/\\-]+"""))
                    .filter { it.length >= 2 }
                    .distinct()
                all.mapNotNull { entry ->
                    val score = scoreEntry(entry, lowerQuery, tokens)
                    if (score > 0.0) entry to score else null
                }
                    .sortedByDescending { it.second }
                    .map { it.first }
                    .take(8)
            } else {
                emptyList()
            }

            val coreHighImportance = all
                .filter { it.importance >= 0.7f }
                .sortedWith(compareByDescending<MemoryEntry> { it.importance }.thenByDescending { it.updatedAt })
                .take(6)

            val combined = LinkedHashMap<String, MemoryEntry>()
            for (entry in matched) {
                combined[entry.key.lowercase()] = entry
            }
            for (entry in coreHighImportance) {
                combined.putIfAbsent(entry.key.lowercase(), entry)
            }
            if (combined.isEmpty()) {
                all.sortedWith(compareByDescending<MemoryEntry> { it.importance }.thenByDescending { it.updatedAt })
                    .take(5)
                    .forEach { combined[it.key.lowercase()] = it }
            }

            val sb = StringBuilder("=== MEMORI JANGKA PANJANG (AGENT MEMORY) ===\n")
            val footer = "=== AKHIR MEMORI JANGKA PANJANG ==="
            var addedCount = 0

            for (entry in combined.values) {
                val line = "- [${entry.key}] (${entry.type}): ${entry.value}\n"
                if (sb.length + line.length + footer.length > safeMaxChars) {
                    break
                }
                sb.append(line)
                addedCount++
            }

            if (addedCount == 0) return ""
            sb.append(footer)
            return sb.toString()
        }
    }

    fun forget(context: Context, key: String): Boolean {
        val cleanKey = key.trim()
        if (cleanKey.isEmpty()) return false
        synchronized(lock) {
            val entries = loadEntriesLocked(context).toMutableList()
            val removed = entries.removeAll { it.key.equals(cleanKey, ignoreCase = true) }
            if (removed) {
                saveEntriesLocked(context, entries)
            }
            return removed
        }
    }

    fun clearAll(context: Context) {
        synchronized(lock) {
            try {
                val internalFile = File(context.filesDir, FILE_NAME)
                if (internalFile.exists()) internalFile.delete()
            } catch (_: Throwable) {
            }
            try {
                val externalFile = File(EXTERNAL_DIR_PATH, FILE_NAME)
                if (externalFile.exists() && externalFile.canWrite()) {
                    externalFile.delete()
                }
            } catch (_: Throwable) {
            }
        }
    }

    fun getAll(context: Context): List<MemoryEntry> {
        synchronized(lock) {
            return loadEntriesLocked(context)
                .sortedWith(compareByDescending<MemoryEntry> { it.importance }.thenByDescending { it.updatedAt })
        }
    }

    fun extractFromConversation(
        context: Context,
        userMessage: String,
        assistantReply: String
    ) {
        val text = userMessage.trim()
        if (text.isEmpty()) return

        val lower = text.lowercase()
        val isQuestionAboutName = lower.contains("siapa nama saya") || lower.contains("nama saya siapa")
        val isQuestionAboutLocation = lower.contains("di mana saya tinggal") || lower.contains("dimana saya tinggal")
        val isQuestionAboutProject = lower.contains("apa proyek saya") || lower.contains("proyek saya apa")

        if (!isQuestionAboutName) {
            val nameMatch = Regex(
                """(?i)\b(?:nama\s+saya\s+(?:adalah\s+)?|panggil\s+saya\s+|saya\s+bernama\s+)([a-zA-Z0-9][a-zA-Z0-9 ._-]{1,40}?)(?=[.!?\n,;]|$)"""
            ).find(text)
            val extractedName = nameMatch?.groupValues?.getOrNull(1)?.trim()
            if (!extractedName.isNullOrBlank() &&
                !extractedName.equals("siapa", ignoreCase = true) &&
                !extractedName.equals("apa", ignoreCase = true)
            ) {
                remember(
                    context = context,
                    type = "profile",
                    key = "user.name",
                    value = extractedName,
                    importance = 0.9f,
                    tags = listOf("user", "name", "auto")
                )
            }
        }

        val likesMatch = Regex(
            """(?i)\b(?:saya\s+(?:sangat\s+)?(?:suka|menyukai|gemar)|hobi\s+saya\s+(?:adalah\s+)?)([^.!?\n;]{2,80})"""
        ).find(text)
        val extractedLikes = likesMatch?.groupValues?.getOrNull(1)?.trim()
        if (!extractedLikes.isNullOrBlank() && !lower.contains("apa yang saya suka")) {
            remember(
                context = context,
                type = "preference",
                key = "user.likes",
                value = extractedLikes,
                importance = 0.75f,
                tags = listOf("user", "preference", "auto")
            )
        }

        if (!isQuestionAboutLocation) {
            val locationMatch = Regex(
                """(?i)\b(?:saya\s+tinggal\s+di|rumah\s+saya\s+di|domisili\s+saya\s+di)\s+([^.!?\n;]{2,70})"""
            ).find(text)
            val extractedLocation = locationMatch?.groupValues?.getOrNull(1)?.trim()
            if (!extractedLocation.isNullOrBlank()) {
                remember(
                    context = context,
                    type = "profile",
                    key = "user.location",
                    value = extractedLocation,
                    importance = 0.85f,
                    tags = listOf("user", "location", "auto")
                )
            }
        }

        if (!isQuestionAboutProject) {
            val projectMatch = Regex(
                """(?i)\b(?:proyek\s+saya\s+(?:adalah\s+|bernama\s+)?|project\s+saya\s+(?:adalah\s+)?|saya\s+sedang\s+mengerjakan\s+proyek\s+)([^.!?\n;]{2,80})"""
            ).find(text)
            val extractedProject = projectMatch?.groupValues?.getOrNull(1)?.trim()
            if (!extractedProject.isNullOrBlank() && !extractedProject.equals("apa", ignoreCase = true)) {
                remember(
                    context = context,
                    type = "project",
                    key = "user.project",
                    value = extractedProject,
                    importance = 0.85f,
                    tags = listOf("user", "project", "auto")
                )
            }
        }

        // Also scan assistantReply for explicit remember summaries if needed (no-op unless structured)
        if (assistantReply.isNotBlank()) {
            // Reserved for future reply-based fact extraction; heuristics focus on authoritative user facts.
        }
    }

    private fun scoreEntry(
        entry: MemoryEntry,
        lowerQuery: String,
        queryTokens: List<String>
    ): Double {
        val keyLower = entry.key.lowercase()
        val valLower = entry.value.lowercase()
        val typeLower = entry.type.lowercase()
        val tagsLower = entry.tags.joinToString(" ").lowercase()

        var score = 0.0
        if (keyLower == lowerQuery) score += 10.0
        else if (keyLower.contains(lowerQuery)) score += 5.0

        if (valLower.contains(lowerQuery)) score += 4.5
        if (tagsLower.contains(lowerQuery)) score += 3.0
        if (typeLower.contains(lowerQuery)) score += 2.0

        for (token in queryTokens) {
            if (keyLower.contains(token)) score += 2.0
            if (valLower.contains(token)) score += 1.5
            if (tagsLower.contains(token)) score += 1.2
            if (typeLower.contains(token)) score += 0.8
        }

        return if (score > 0.0) score + entry.importance else 0.0
    }

    private fun pruneToMaxEntries(entries: List<MemoryEntry>): List<MemoryEntry> {
        if (entries.size <= MAX_ENTRIES) return entries
        return entries
            .sortedWith(compareByDescending<MemoryEntry> { it.importance }.thenByDescending { it.updatedAt })
            .take(MAX_ENTRIES)
    }

    private fun loadEntriesLocked(context: Context): List<MemoryEntry> {
        val internalFile = File(context.filesDir, FILE_NAME)
        val externalFile = File(EXTERNAL_DIR_PATH, FILE_NAME)
        val targetFile = when {
            internalFile.exists() && internalFile.canRead() -> internalFile
            externalFile.exists() && externalFile.canRead() -> externalFile
            else -> return emptyList()
        }

        return try {
            val raw = targetFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) return emptyList()
            val array = JSONArray(raw)
            val list = mutableListOf<MemoryEntry>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val key = obj.optString("key", "").trim()
                val value = obj.optString("value", "").trim()
                if (key.isEmpty() || value.isEmpty()) continue
                val tagsJson = obj.optJSONArray("tags") ?: JSONArray()
                val tags = mutableListOf<String>()
                for (t in 0 until tagsJson.length()) {
                    val tag = tagsJson.optString(t, "").trim()
                    if (tag.isNotEmpty()) tags.add(tag)
                }
                list.add(
                    MemoryEntry(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        type = obj.optString("type", "fact").ifBlank { "fact" },
                        key = key,
                        value = value,
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
                        importance = obj.optDouble("importance", 0.5).toFloat().coerceIn(0f, 1f),
                        tags = tags
                    )
                )
            }
            list
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun saveEntriesLocked(context: Context, entries: List<MemoryEntry>) {
        val array = JSONArray()
        for (entry in entries) {
            val tagsArray = JSONArray()
            entry.tags.forEach { tagsArray.put(it) }
            val obj = JSONObject().apply {
                put("id", entry.id)
                put("type", entry.type)
                put("key", entry.key)
                put("value", entry.value)
                put("createdAt", entry.createdAt)
                put("updatedAt", entry.updatedAt)
                put("importance", entry.importance.toDouble())
                put("tags", tagsArray)
            }
            array.put(obj)
        }
        val jsonText = array.toString(2)

        try {
            val internalFile = File(context.filesDir, FILE_NAME)
            internalFile.parentFile?.mkdirs()
            internalFile.writeText(jsonText, Charsets.UTF_8)
        } catch (_: Throwable) {
        }

        try {
            val externalDir = File(EXTERNAL_DIR_PATH)
            if (externalDir.exists() || externalDir.mkdirs()) {
                if (externalDir.canWrite()) {
                    File(externalDir, FILE_NAME).writeText(jsonText, Charsets.UTF_8)
                }
            }
        } catch (_: Throwable) {
        }
    }
}
