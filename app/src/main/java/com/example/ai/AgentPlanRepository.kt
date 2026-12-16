package com.example.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class AgentStepStatus {
    PENDING,
    DONE,
    FAILED
}

data class AgentStep(
    val id: String,
    val description: String,
    val status: AgentStepStatus = AgentStepStatus.PENDING
)

data class AgentPlan(
    val goal: String,
    val steps: List<AgentStep> = emptyList(),
    val currentStepIndex: Int = 0,
    val sessionId: String = "",
    val estimatedIterations: Int = 0,
    val actualIterations: Int = 0
)

data class AgentSessionPlanMetrics(
    val estimatedIterations: Int = 0,
    val actualIterations: Int = 0
)

object AgentPlanRepository {
    private const val FILE_NAME = "agent_plan.json"
    private val lock = Any()
    @Volatile
    private var appContext: Context? = null
    private val sessionMetricsCache = mutableMapOf<String, AgentSessionPlanMetrics>()

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun savePlan(context: Context, plan: AgentPlan) {
        synchronized(lock) {
            appContext = context.applicationContext
            try {
                if (plan.sessionId.isNotBlank()) {
                    val existing = sessionMetricsCache[plan.sessionId] ?: AgentSessionPlanMetrics()
                    sessionMetricsCache[plan.sessionId] = AgentSessionPlanMetrics(
                        estimatedIterations = if (plan.estimatedIterations > 0) plan.estimatedIterations else existing.estimatedIterations,
                        actualIterations = if (plan.actualIterations > 0) plan.actualIterations else existing.actualIterations
                    )
                }

                val file = File(context.filesDir, FILE_NAME)
                val existingSessionMetrics = readSessionMetricsFromFile(file)
                for ((k, v) in existingSessionMetrics) {
                    if (!sessionMetricsCache.containsKey(k)) {
                        sessionMetricsCache[k] = v
                    }
                }

                val stepsArray = JSONArray()
                for (step in plan.steps) {
                    val stepObj = JSONObject().apply {
                        put("id", step.id)
                        put("description", step.description)
                        put("status", step.status.name)
                    }
                    stepsArray.put(stepObj)
                }

                val root = JSONObject().apply {
                    put("goal", plan.goal)
                    put("steps", stepsArray)
                    put("currentStepIndex", plan.currentStepIndex)
                    put("sessionId", plan.sessionId)
                    put("estimatedIterations", plan.estimatedIterations)
                    put("actualIterations", plan.actualIterations)
                    put("sessionMetrics", buildSessionMetricsJson())
                }
                file.writeText(root.toString(2), Charsets.UTF_8)
            } catch (_: Throwable) {
            }
        }
    }

    fun updateEstimate(sessionId: String, estimated: Int) {
        val ctx = appContext
        if (ctx != null) {
            updateEstimate(ctx, sessionId, estimated)
        } else {
            synchronized(lock) {
                val safeKey = sessionId.ifBlank { "default" }
                val prev = sessionMetricsCache[safeKey] ?: AgentSessionPlanMetrics()
                sessionMetricsCache[safeKey] = prev.copy(estimatedIterations = estimated.coerceAtLeast(0))
            }
        }
    }

    fun updateEstimate(context: Context, sessionId: String, estimated: Int) {
        synchronized(lock) {
            appContext = context.applicationContext
            val safeKey = sessionId.ifBlank { "default" }
            val bounded = estimated.coerceAtLeast(0)
            try {
                val file = File(context.filesDir, FILE_NAME)
                val root = if (file.exists()) {
                    val raw = file.readText(Charsets.UTF_8)
                    if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
                } else {
                    JSONObject()
                }

                mergeSessionMetricsFromJson(root.optJSONObject("sessionMetrics"))
                val prev = sessionMetricsCache[safeKey] ?: AgentSessionPlanMetrics()
                sessionMetricsCache[safeKey] = prev.copy(estimatedIterations = bounded)

                if (root.optString("sessionId", "") == safeKey || !root.has("sessionId")) {
                    root.put("sessionId", safeKey)
                    root.put("estimatedIterations", bounded)
                }
                root.put("sessionMetrics", buildSessionMetricsJson())
                file.writeText(root.toString(2), Charsets.UTF_8)
            } catch (_: Throwable) {
            }
        }
    }

    fun recordIteration(sessionId: String, iter: Int) {
        val ctx = appContext
        if (ctx != null) {
            recordIteration(ctx, sessionId, iter)
        } else {
            synchronized(lock) {
                val safeKey = sessionId.ifBlank { "default" }
                val prev = sessionMetricsCache[safeKey] ?: AgentSessionPlanMetrics()
                sessionMetricsCache[safeKey] = prev.copy(actualIterations = iter.coerceAtLeast(0))
            }
        }
    }

    fun recordIteration(context: Context, sessionId: String, iter: Int) {
        synchronized(lock) {
            appContext = context.applicationContext
            val safeKey = sessionId.ifBlank { "default" }
            val bounded = iter.coerceAtLeast(0)
            try {
                val file = File(context.filesDir, FILE_NAME)
                val root = if (file.exists()) {
                    val raw = file.readText(Charsets.UTF_8)
                    if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
                } else {
                    JSONObject()
                }

                mergeSessionMetricsFromJson(root.optJSONObject("sessionMetrics"))
                val prev = sessionMetricsCache[safeKey] ?: AgentSessionPlanMetrics()
                sessionMetricsCache[safeKey] = prev.copy(actualIterations = bounded)

                if (root.optString("sessionId", "") == safeKey || !root.has("sessionId")) {
                    root.put("sessionId", safeKey)
                    root.put("actualIterations", bounded)
                }
                root.put("sessionMetrics", buildSessionMetricsJson())
                file.writeText(root.toString(2), Charsets.UTF_8)
            } catch (_: Throwable) {
            }
        }
    }

    fun getSessionMetrics(context: Context, sessionId: String): AgentSessionPlanMetrics {
        synchronized(lock) {
            appContext = context.applicationContext
            val safeKey = sessionId.ifBlank { "default" }
            try {
                val file = File(context.filesDir, FILE_NAME)
                if (file.exists()) {
                    val raw = file.readText(Charsets.UTF_8)
                    if (raw.isNotBlank()) {
                        val root = JSONObject(raw)
                        mergeSessionMetricsFromJson(root.optJSONObject("sessionMetrics"))
                    }
                }
            } catch (_: Throwable) {
            }
            return sessionMetricsCache[safeKey] ?: AgentSessionPlanMetrics()
        }
    }

    private fun readSessionMetricsFromFile(file: File): Map<String, AgentSessionPlanMetrics> {
        val result = mutableMapOf<String, AgentSessionPlanMetrics>()
        if (!file.exists()) return result
        return try {
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) return result
            val root = JSONObject(raw)
            val metricsObj = root.optJSONObject("sessionMetrics") ?: return result
            val keys = metricsObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val entry = metricsObj.optJSONObject(k) ?: continue
                result[k] = AgentSessionPlanMetrics(
                    estimatedIterations = entry.optInt("estimatedIterations", 0),
                    actualIterations = entry.optInt("actualIterations", 0)
                )
            }
            result
        } catch (_: Throwable) {
            result
        }
    }

    private fun mergeSessionMetricsFromJson(metricsObj: JSONObject?) {
        if (metricsObj == null) return
        val keys = metricsObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val entry = metricsObj.optJSONObject(k) ?: continue
            if (!sessionMetricsCache.containsKey(k)) {
                sessionMetricsCache[k] = AgentSessionPlanMetrics(
                    estimatedIterations = entry.optInt("estimatedIterations", 0),
                    actualIterations = entry.optInt("actualIterations", 0)
                )
            }
        }
    }

    private fun buildSessionMetricsJson(): JSONObject {
        val obj = JSONObject()
        for ((key, metrics) in sessionMetricsCache) {
            obj.put(
                key,
                JSONObject().apply {
                    put("estimatedIterations", metrics.estimatedIterations)
                    put("actualIterations", metrics.actualIterations)
                }
            )
        }
        return obj
    }

    fun loadPlan(context: Context): AgentPlan? {
        synchronized(lock) {
            appContext = context.applicationContext
            return try {
                val file = File(context.filesDir, FILE_NAME)
                if (!file.exists()) return null
                val raw = file.readText(Charsets.UTF_8)
                if (raw.isBlank()) return null

                val root = JSONObject(raw)
                val goal = root.optString("goal", "")
                val currentStepIndex = root.optInt("currentStepIndex", 0)
                val sessionId = root.optString("sessionId", "")
                val estimatedIterations = root.optInt("estimatedIterations", 0)
                val actualIterations = root.optInt("actualIterations", 0)
                val stepsArray = root.optJSONArray("steps") ?: JSONArray()
                val steps = mutableListOf<AgentStep>()

                for (i in 0 until stepsArray.length()) {
                    val obj = stepsArray.optJSONObject(i) ?: continue
                    val id = obj.optString("id", (i + 1).toString())
                    val desc = obj.optString("description", "")
                    val statusStr = obj.optString("status", AgentStepStatus.PENDING.name)
                    val status = try {
                        AgentStepStatus.valueOf(statusStr)
                    } catch (_: IllegalArgumentException) {
                        AgentStepStatus.PENDING
                    }
                    if (desc.isNotBlank()) {
                        steps.add(AgentStep(id = id, description = desc, status = status))
                    }
                }

                AgentPlan(
                    goal = goal,
                    steps = steps,
                    currentStepIndex = currentStepIndex.coerceIn(0, (steps.size - 1).coerceAtLeast(0)),
                    sessionId = sessionId,
                    estimatedIterations = estimatedIterations,
                    actualIterations = actualIterations
                )
            } catch (_: Throwable) {
                null
            }
        }
    }

    fun clearPlan(context: Context) {
        synchronized(lock) {
            appContext = context.applicationContext
            try {
                val file = File(context.filesDir, FILE_NAME)
                if (file.exists()) {
                    file.delete()
                }
                sessionMetricsCache.clear()
            } catch (_: Throwable) {
            }
        }
    }

    fun formatPlanForPrompt(plan: AgentPlan): String {
        return buildString {
            appendLine("=== MEMORI RENCANA AGENT ===")
            appendLine("Tujuan Utama: ${plan.goal}")
            if (plan.estimatedIterations > 0) {
                appendLine("Estimasi Iterasi: ${plan.estimatedIterations} (terpakai: ${plan.actualIterations})")
            }
            if (plan.steps.isNotEmpty()) {
                val stepPos = (plan.currentStepIndex + 1).coerceIn(1, plan.steps.size)
                appendLine("Progres Langkah: $stepPos/${plan.steps.size}")
                plan.steps.forEachIndexed { idx, step ->
                    val marker = when (step.status) {
                        AgentStepStatus.DONE -> "[DONE]"
                        AgentStepStatus.FAILED -> "[FAILED]"
                        AgentStepStatus.PENDING -> if (idx == plan.currentStepIndex) "[CURRENT]" else "[PENDING]"
                    }
                    appendLine("${idx + 1}. $marker ${step.description}")
                }
            }
            append("=== AKHIR RENCANA ===")
        }
    }
}
