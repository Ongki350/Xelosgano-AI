package com.example.ai

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object AgentSubagentRunner {
    private const val MAX_SUBAGENT_ITERATIONS = 5
    private val TOOL_REGEX = Regex("""\[TOOL\]\s*(\w+)\s*([\s\S]*?)(?=\n\[TOOL\]|\n\[DONE\]|\n\[ASK_USER\]|$)""")

    @JvmOverloads
    suspend fun runSubagent(
        task: String,
        context: Context,
        preferCloud: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        val cleanTask = task.trim()
        if (cleanTask.isEmpty()) {
            return@withContext "Error: Deskripsi tugas subagent kosong."
        }

        val settings = SettingsRepository.load(context)
        val localHandle = ModelHandleHolder.handle
        val useCloud = settings.openRouterApiKey.isNotBlank() && (preferCloud || localHandle == 0L)

        if (!useCloud && localHandle == 0L) {
            return@withContext "Error: Tidak ada model AI aktif (lokal atau OpenRouter) untuk menjalankan subagent."
        }

        val subagentSystemPrompt = buildString {
            appendLine("Kamu adalah Subagent spesialis Xelosgano AI.")
            appendLine("Tugasmu adalah menyelesaikan SATU subtugas yang didelegasikan secara mandiri (maksimal $MAX_SUBAGENT_ITERATIONS iterasi), lalu mengembalikan RINGKASAN padat yang akurat.")
            appendLine()
            appendLine("Tools yang tersedia (gunakan format [TOOL] <nama_tool>):")
            appendLine("- Semua tool AgentToolExecutor (read_file, write_file, edit_file, glob, grep, list_dir, web_search, fetch_url, run_python, run_js, run_shell, extract_zip, load_skill, list_skills, remember, recall, dll).")
            appendLine("- DILARANG memanggil spawn_subagent di dalam subagent.")
            appendLine("- Jika subtugas selesai, akhiri respons dengan [DONE] diikuti ringkasan temuan/hasil.")
        }.trimIndent()

        val messages = mutableListOf(
            ChatMessage(
                role = "user",
                content = "Subtugas yang harus diselesaikan:\n$cleanTask"
            )
        )
        val observations = mutableListOf<String>()
        var lastAiText = ""

        for (iter in 0 until MAX_SUBAGENT_ITERATIONS) {
            val compacted = compactMessages(messages, maxChars = if (useCloud) 24000 else (settings.nCtx * 3).coerceIn(4000, 24000))
            val rawResponse = try {
                if (useCloud) {
                    OpenRouterRepository.generate(
                        messages = compacted,
                        apiKey = settings.openRouterApiKey,
                        model = settings.openRouterModel,
                        systemPrompt = subagentSystemPrompt
                    )
                } else {
                    val prompt = buildChatMLPrompt(subagentSystemPrompt, compacted)
                    val safeMaxTokens = settings.maxTokens.coerceIn(32, settings.nCtx.coerceAtLeast(256))
                    ModelHandleHolder.inferenceMutex.withLock {
                        withContext(Dispatchers.Default) {
                            LlamaNativeBridge.nativeGenerate(
                                handle = localHandle,
                                prompt = prompt,
                                maxTokens = safeMaxTokens,
                                temperature = settings.temperature,
                                topK = settings.topK
                            )
                        }
                    }
                }
            } catch (t: Throwable) {
                return@withContext "Error: Subagent gagal memanggil AI pada iterasi ${iter + 1}: ${t.message}"
            }

            val aiText = rawResponse.substringBefore("<|im_end|>").trim()
            lastAiText = aiText
            val normalized = aiText.replace("\r\n", "\n")

            val toolCalls = TOOL_REGEX.findAll(normalized)
                .map { it.groupValues[1].trim().lowercase() to it.groupValues[2].trim() }
                .filter { it.first.isNotEmpty() }
                .toList()
            val hasDone = normalized.contains("[DONE]", ignoreCase = true)

            if (toolCalls.isEmpty()) {
                val summary = stripToolMarkers(aiText).ifBlank {
                    observations.joinToString("\n").ifBlank { "Subtugas selesai tanpa output tambahan." }
                }
                return@withContext formatSubagentSummary(cleanTask, summary, observations)
            }

            val readOnlyCalls = toolCalls.withIndex().filter { AgentToolExecutor.isReadOnlyTool(it.value.first) }
            val writeExecCalls = toolCalls.withIndex().filterNot { AgentToolExecutor.isReadOnlyTool(it.value.first) }

            val resultsByIndex = arrayOfNulls<String>(toolCalls.size)

            if (readOnlyCalls.isNotEmpty()) {
                coroutineScope {
                    readOnlyCalls.map { indexed ->
                        async(Dispatchers.IO) {
                            val (name, args) = indexed.value
                            val out = AgentToolExecutor.executeToolAsync(name, args, context, preferCloud)
                            indexed.index to "[Subagent:$name]\n${truncate(out, 2500)}"
                        }
                    }.awaitAll().forEach { (idx, text) ->
                        resultsByIndex[idx] = text
                    }
                }
            }

            for (indexed in writeExecCalls) {
                val (name, args) = indexed.value
                val out = if (name == "spawn_subagent") {
                    "Error: Subagent tidak boleh memanggil spawn_subagent secara rekursif."
                } else if (settings.isSafeModeEnabled && AgentToolExecutor.requiresSafeModeConfirmation(name, args)) {
                    "Error: Tool berbahaya '$name' diblokir oleh Mode Aman di dalam subagent."
                } else {
                    AgentToolExecutor.executeToolAsync(name, args, context, preferCloud)
                }
                resultsByIndex[indexed.index] = "[Subagent:$name]\n${truncate(out, 2500)}"
            }

            val iterOutput = resultsByIndex.filterNotNull().joinToString("\n\n")
            observations.add(iterOutput)

            if (hasDone) {
                val closing = stripToolMarkers(aiText)
                val summary = if (closing.isNotBlank()) closing else iterOutput
                return@withContext formatSubagentSummary(cleanTask, summary, observations)
            }

            messages.add(ChatMessage(role = "assistant", content = aiText))
            messages.add(
                ChatMessage(
                    role = "user",
                    content = "Hasil tool subagent:\n$iterOutput\n\nJika subtugas sudah cukup terjawab, berikan ringkasan akhir dan tutup dengan [DONE]."
                )
            )
        }

        val finalSummary = stripToolMarkers(lastAiText).ifBlank {
            observations.lastOrNull() ?: "Subagent mencapai batas $MAX_SUBAGENT_ITERATIONS iterasi."
        }
        formatSubagentSummary(cleanTask, finalSummary, observations)
    }

    private fun formatSubagentSummary(
        task: String,
        summary: String,
        observations: List<String>
    ): String {
        return buildString {
            appendLine("=== RINGKASAN SUBAGENT ===")
            appendLine("Subtugas: ${task.lineSequence().firstOrNull().orEmpty().take(120)}")
            appendLine(summary.trim())
            if (observations.isNotEmpty() && summary.length < 80) {
                appendLine()
                appendLine("Catatan Eksekusi Terakhir:")
                appendLine(truncate(observations.last(), 1200))
            }
            append("=== AKHIR SUBAGENT ===")
        }
    }

    private fun buildChatMLPrompt(systemPrompt: String, messages: List<ChatMessage>): String {
        return buildString {
            append("<|im_start|>system\n")
            append(systemPrompt)
            append("<|im_end|>\n")
            for (msg in messages) {
                val role = if (msg.role == "assistant") "assistant" else "user"
                append("<|im_start|>").append(role).append("\n")
                append(msg.content)
                append("<|im_end|>\n")
            }
            append("<|im_start|>assistant\n")
        }
    }

    private fun compactMessages(messages: List<ChatMessage>, maxChars: Int): List<ChatMessage> {
        if (messages.size <= 3) return messages
        val total = messages.sumOf { it.content.length }
        if (total <= maxChars) return messages

        val first = messages.first()
        val tail = messages.takeLast(4).toMutableList()
        var budget = maxChars - first.content.length
        val keptTail = mutableListOf<ChatMessage>()
        for (msg in tail.asReversed()) {
            if (budget - msg.content.length >= 0 || keptTail.isEmpty()) {
                keptTail.add(0, msg)
                budget -= msg.content.length
            }
        }
        return listOf(first) + keptTail
    }

    private fun stripToolMarkers(text: String): String {
        val normalized = text.replace("\r\n", "\n")
        return TOOL_REGEX.replace(normalized, "")
            .replace("[DONE]", "", ignoreCase = true)
            .replace("[ASK_USER]", "", ignoreCase = true)
            .trim()
    }

    private fun truncate(text: String, maxChars: Int): String {
        val clean = text.trim()
        return if (clean.length <= maxChars) clean else clean.take(maxChars) + "\n... [dipotong]"
    }
}
