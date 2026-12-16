package com.example.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class AgentState(
    val goal: String = "",
    val completedSteps: List<String> = emptyList(),
    val lastOutput: String = "",
    val status: String = STATUS_RUNNING
) {
    companion object {
        const val STATUS_RUNNING = "RUNNING"
        const val STATUS_WAITING_USER = "WAITING_USER"
        const val STATUS_DONE = "DONE"
        const val STATUS_FAILED = "FAILED"
    }
}

object AgentStateRepository {
    private const val FILE_NAME = "agent_state.json"
    private val lock = Any()

    fun save(context: Context, state: AgentState) {
        synchronized(lock) {
            try {
                val file = File(context.filesDir, FILE_NAME)
                val stepsArray = JSONArray()
                for (step in state.completedSteps) {
                    stepsArray.put(step)
                }
                val root = JSONObject().apply {
                    put("goal", state.goal)
                    put("completedSteps", stepsArray)
                    put("lastOutput", state.lastOutput)
                    put("status", normalizeStatus(state.status))
                }
                file.writeText(root.toString(2), Charsets.UTF_8)
            } catch (_: Throwable) {
            }
        }
    }

    fun load(context: Context): AgentState? {
        synchronized(lock) {
            return try {
                val file = File(context.filesDir, FILE_NAME)
                if (!file.exists()) return null
                val raw = file.readText(Charsets.UTF_8)
                if (raw.isBlank()) return null

                val root = JSONObject(raw)
                val goal = root.optString("goal", "")
                val lastOutput = root.optString("lastOutput", "")
                val status = normalizeStatus(root.optString("status", AgentState.STATUS_RUNNING))
                val stepsArray = root.optJSONArray("completedSteps") ?: JSONArray()
                val steps = mutableListOf<String>()
                for (i in 0 until stepsArray.length()) {
                    val item = stepsArray.optString(i, "")
                    if (item.isNotBlank()) {
                        steps.add(item)
                    }
                }
                AgentState(
                    goal = goal,
                    completedSteps = steps,
                    lastOutput = lastOutput,
                    status = status
                )
            } catch (_: Throwable) {
                null
            }
        }
    }

    fun clear(context: Context) {
        synchronized(lock) {
            try {
                val file = File(context.filesDir, FILE_NAME)
                if (file.exists()) {
                    file.delete()
                }
            } catch (_: Throwable) {
            }
        }
    }

    fun formatForPrompt(state: AgentState): String {
        return buildString {
            appendLine("=== MEMORI EKSEKUSI AGENT ===")
            appendLine("Tujuan: ${state.goal}")
            appendLine("Status: ${state.status}")
            if (state.completedSteps.isNotEmpty()) {
                appendLine("Langkah Selesai (${state.completedSteps.size}):")
                state.completedSteps.takeLast(8).forEachIndexed { idx, step ->
                    appendLine("${idx + 1}. $step")
                }
            }
            if (state.lastOutput.isNotBlank()) {
                val trimmedOutput = state.lastOutput.trim()
                val snippet = if (trimmedOutput.length > 1200) {
                    trimmedOutput.take(1200) + "... [dipotong]"
                } else {
                    trimmedOutput
                }
                appendLine("Output Terakhir:")
                appendLine(snippet)
            }
            append("=== AKHIR MEMORI ===")
        }
    }

    private fun normalizeStatus(status: String): String {
        return when (status.trim().uppercase()) {
            AgentState.STATUS_RUNNING,
            AgentState.STATUS_WAITING_USER,
            AgentState.STATUS_DONE,
            AgentState.STATUS_FAILED -> status.trim().uppercase()
            else -> AgentState.STATUS_RUNNING
        }
    }
}
