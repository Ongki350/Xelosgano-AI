package com.example.ai

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException

data class RuleBasedEntry(
    val question: String,
    val answer: String
)

object RuleBasedAiHelper {
    const val RULE_BASED_FILENAME = "rule_based.gguf"
    private const val BUFFER_SIZE = 1024 * 64

    fun isRuleBasedFile(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() == 0L) return false
        return try {
            FileInputStream(file).use { input ->
                val header = ByteArray(4)
                val read = input.read(header)
                if (read < 4) {
                    true
                } else {
                    val isGgufMagic =
                        header[0] == 0x47.toByte() && // 'G'
                        header[1] == 0x47.toByte() && // 'G'
                        header[2] == 0x55.toByte() && // 'U'
                        header[3] == 0x46.toByte()    // 'F'
                    !isGgufMagic
                }
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun loadRuleBased(file: File): List<RuleBasedEntry> {
        if (!file.exists() || !file.isFile || !isRuleBasedFile(file)) {
            return emptyList()
        }

        val rawContent = try {
            file.readText(Charsets.UTF_8).trimStart('\uFEFF').trim()
        } catch (_: Throwable) {
            return emptyList()
        }
        if (rawContent.isEmpty()) {
            return emptyList()
        }

        // 1. Coba parse sebagai JSON: [{"q": "...", "a": "..."}]
        try {
            val jsonArray = JSONArray(rawContent)
            val jsonEntries = mutableListOf<RuleBasedEntry>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.optJSONObject(i) ?: continue
                val q = obj.optString("q", "")
                    .ifBlank { obj.optString("question", "") }
                    .trim()
                val a = obj.optString("a", "")
                    .ifBlank { obj.optString("answer", "") }
                    .trim()
                if (q.isNotEmpty() && a.isNotEmpty()) {
                    jsonEntries.add(RuleBasedEntry(question = q, answer = a))
                }
            }
            return jsonEntries
        } catch (_: Throwable) {
            // Bukan JSON valid — fallback ke parser teks lama (Q: ... A: ...)
        }

        return parseTextEntries(rawContent)
    }

    private fun parseTextEntries(content: String): List<RuleBasedEntry> {
        val entries = mutableListOf<RuleBasedEntry>()
        var currentQuestion: StringBuilder? = null
        var currentAnswer: StringBuilder? = null
        var readingAnswer = false

        fun flushCurrent() {
            val q = currentQuestion?.toString()?.trim().orEmpty()
            val a = currentAnswer?.toString()?.trim().orEmpty()
            if (q.isNotEmpty() && a.isNotEmpty()) {
                entries.add(RuleBasedEntry(question = q, answer = a))
            }
            currentQuestion = null
            currentAnswer = null
            readingAnswer = false
        }

        content.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trimStart('\uFEFF').trim()
            when {
                trimmed.startsWith("Q:", ignoreCase = true) -> {
                    flushCurrent()
                    currentQuestion = StringBuilder(trimmed.substring(2).trim())
                    readingAnswer = false
                }
                trimmed.startsWith("A:", ignoreCase = true) -> {
                    if (currentQuestion != null) {
                        currentAnswer = StringBuilder(trimmed.substring(2).trim())
                        readingAnswer = true
                    }
                }
                trimmed.isNotEmpty() -> {
                    if (readingAnswer && currentAnswer != null) {
                        if (currentAnswer!!.isNotEmpty()) currentAnswer!!.append('\n')
                        currentAnswer!!.append(trimmed)
                    } else if (currentQuestion != null) {
                        if (currentQuestion!!.isNotEmpty()) currentQuestion!!.append(' ')
                        currentQuestion!!.append(trimmed)
                    }
                }
            }
        }
        flushCurrent()
        return entries
    }

    fun answer(question: String, entries: List<RuleBasedEntry>): String {
        val normalizedQuestion = question.trim()
        if (normalizedQuestion.isEmpty()) {
            return "Maaf, saya tidak tahu. Silakan tambahkan pertanyaan ini ke file Anda."
        }
        val matched = entries.firstOrNull { entry ->
            entry.question.trim().equals(normalizedQuestion, ignoreCase = true)
        }
        return matched?.answer
            ?: "Maaf, saya tidak tahu. Silakan tambahkan pertanyaan ini ke file Anda."
    }

    fun saveToInternal(context: Context, uri: Uri): File {
        val target = File(context.filesDir, RULE_BASED_FILENAME)
        val tempTarget = File(context.filesDir, "$RULE_BASED_FILENAME.tmp")
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Tidak bisa membuka file Rule-Based dari URI")

        try {
            inputStream.use { input ->
                FileOutputStream(tempTarget).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    var bytesRead: Int
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                    }
                    output.flush()
                }
            }
            if (target.exists()) {
                target.delete()
            }
            if (!tempTarget.renameTo(target)) {
                tempTarget.copyTo(target, overwrite = true)
                tempTarget.delete()
            }
        } catch (t: Throwable) {
            if (tempTarget.exists()) {
                tempTarget.delete()
            }
            throw t
        }
        return target
    }

    fun getInternalFile(context: Context): File? {
        val file = File(context.filesDir, RULE_BASED_FILENAME)
        return if (file.exists() && file.length() > 0L) file else null
    }
}
