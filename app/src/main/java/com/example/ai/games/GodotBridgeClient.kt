package com.example.ai.games

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class GodotCommand(
    val action: String,
    val pos: List<Int>? = null,
    val args: Map<String, Any?> = emptyMap(),
    val reason: String = ""
) {
    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("action", action)
        if (!pos.isNullOrEmpty()) {
            val arr = JSONArray()
            pos.forEach { arr.put(it) }
            put("pos", arr)
        }
        if (args.isNotEmpty()) {
            val argsObj = JSONObject()
            args.forEach { (k, v) ->
                if (v != null) argsObj.put(k, v)
            }
            if (argsObj.length() > 0) {
                put("args", argsObj)
            }
        }
        if (reason.isNotBlank()) {
            put("reason", reason)
        }
    }

    fun toJsonString(): String = toJsonObject().toString()
}

data class GodotState(
    val steve: JSONObject = JSONObject(),
    val world: JSONObject = JSONObject(),
    val entities: JSONArray = JSONArray(),
    val rawJson: String = "{}"
) {
    fun stevePos(): List<Int>? {
        val posAny = steve.opt("pos") ?: return null
        return when (posAny) {
            is JSONArray -> {
                if (posAny.length() >= 3) {
                    listOf(posAny.optInt(0), posAny.optInt(1), posAny.optInt(2))
                } else null
            }
            is JSONObject -> {
                listOf(posAny.optInt("x"), posAny.optInt("y"), posAny.optInt("z"))
            }
            else -> null
        }
    }

    fun steveHealth(): Int? = if (steve.has("health")) steve.optInt("health", 20) else null
    fun steveHunger(): Int? = if (steve.has("hunger")) steve.optInt("hunger", 20) else null
    fun steveInventory(): Map<String, Int> {
        val invObj = steve.optJSONObject("inventory") ?: return emptyMap()
        val result = linkedMapOf<String, Int>()
        val keys = invObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = invObj.optInt(k, 0)
            if (v > 0) result[k] = v
        }
        return result
    }

    fun toCompactJsonString(): String = JSONObject().apply {
        put("steve", steve)
        put("world", world)
        put("entities", entities)
    }.toString()
}

data class GodotResponse(
    val success: Boolean,
    val message: String,
    val state: GodotState? = null,
    val httpCode: Int = 0,
    val rawBody: String = ""
)

object GodotBridgeClient {
    const val DEFAULT_URL = "http://localhost:8080"
    private const val CONNECT_TIMEOUT_MS = 5000
    private const val READ_TIMEOUT_MS = 8000

    fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isBlank()) return DEFAULT_URL
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    fun isValidHttpUrl(rawUrl: String): Boolean {
        val normalized = normalizeBaseUrl(rawUrl)
        return try {
            val u = URL(normalized)
            (u.protocol == "http" || u.protocol == "https") && u.host.isNotBlank()
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun sendCommand(url: String, command: GodotCommand): GodotResponse =
        withContext(Dispatchers.IO) {
            val base = normalizeBaseUrl(url)
            if (!isValidHttpUrl(base)) {
                return@withContext GodotResponse(
                    success = false,
                    message = "URL Godot tidak valid: $url"
                )
            }
            var conn: HttpURLConnection? = null
            try {
                val endpoint = URL("$base/command")
                conn = (endpoint.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    doOutput = true
                    doInput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("Accept", "application/json")
                }

                val payload = command.toJsonString()
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(payload)
                    writer.flush()
                }

                val code = conn.responseCode
                val body = readBody(conn, code)
                val parsed = parseResponseJson(body, code)
                parsed
            } catch (t: Throwable) {
                GodotResponse(
                    success = false,
                    message = "Gagal terhubung ke Godot ($base/command): ${t.message ?: t::class.java.simpleName}"
                )
            } finally {
                conn?.disconnect()
            }
        }

    suspend fun fetchState(url: String): GodotState? = withContext(Dispatchers.IO) {
        val base = normalizeBaseUrl(url)
        if (!isValidHttpUrl(base)) return@withContext null
        var conn: HttpURLConnection? = null
        try {
            val endpoint = URL("$base/state")
            conn = (endpoint.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            if (code !in 200..299) return@withContext null
            val body = readBody(conn, code)
            parseStateJson(body)
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun testConnection(url: String): Boolean = withContext(Dispatchers.IO) {
        val base = normalizeBaseUrl(url)
        if (!isValidHttpUrl(base)) return@withContext false
        checkEndpointReachable("$base/health") || checkEndpointReachable("$base/")
    }

    private fun checkEndpointReachable(fullUrl: String): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3500
                readTimeout = 3500
                setRequestProperty("Accept", "application/json, text/plain, */*")
            }
            val code = conn.responseCode
            code in 200..399
        } catch (_: Throwable) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    private fun readBody(conn: HttpURLConnection, statusCode: Int): String {
        val stream = if (statusCode in 200..299) conn.inputStream else conn.errorStream
        if (stream == null) return ""
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
    }

    private fun parseResponseJson(rawBody: String, statusCode: Int): GodotResponse {
        val okHttp = statusCode in 200..299
        if (rawBody.isBlank()) {
            return GodotResponse(
                success = okHttp,
                message = if (okHttp) "OK (HTTP $statusCode)" else "HTTP error $statusCode",
                httpCode = statusCode,
                rawBody = rawBody
            )
        }
        return try {
            val obj = JSONObject(rawBody)
            val success = if (obj.has("success")) obj.optBoolean("success", okHttp) else okHttp
            val message = obj.optString("message", obj.optString("msg", if (success) "OK" else "Gagal (HTTP $statusCode)"))
            val stateObj = obj.optJSONObject("state")
            val state = if (stateObj != null) parseStateObject(stateObj) else null
            GodotResponse(
                success = success,
                message = message,
                state = state,
                httpCode = statusCode,
                rawBody = rawBody
            )
        } catch (_: Throwable) {
            GodotResponse(
                success = okHttp,
                message = rawBody.take(180),
                httpCode = statusCode,
                rawBody = rawBody
            )
        }
    }

    fun parseStateJson(rawJson: String): GodotState? {
        if (rawJson.isBlank()) return null
        return try {
            val obj = JSONObject(rawJson)
            val innerState = obj.optJSONObject("state") ?: obj
            parseStateObject(innerState)
        } catch (_: Throwable) {
            null
        }
    }

    private fun parseStateObject(obj: JSONObject): GodotState {
        val steve = obj.optJSONObject("steve") ?: JSONObject()
        val world = obj.optJSONObject("world") ?: JSONObject()
        val entities = obj.optJSONArray("entities") ?: JSONArray()
        return GodotState(
            steve = steve,
            world = world,
            entities = entities,
            rawJson = obj.toString()
        )
    }

    fun parseCommandFromDecisionJson(decisionJson: String): GodotCommand? {
        return try {
            val obj = JSONObject(decisionJson)
            val action = obj.optString("action", "").trim()
            if (action.isBlank()) return null

            val posList: List<Int>? = when (val posVal = obj.opt("pos")) {
                is JSONArray -> if (posVal.length() >= 3) {
                    listOf(posVal.optInt(0), posVal.optInt(1), posVal.optInt(2))
                } else null
                is JSONObject -> listOf(posVal.optInt("x"), posVal.optInt("y"), posVal.optInt("z"))
                else -> null
            }

            val reason = obj.optString("reason", "")
            val args = linkedMapOf<String, Any?>()
            val nestedArgs = obj.optJSONObject("args")
            if (nestedArgs != null) {
                val keys = nestedArgs.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    args[k] = nestedArgs.opt(k)
                }
            }
            val topKeys = obj.keys()
            while (topKeys.hasNext()) {
                val k = topKeys.next()
                if (k !in setOf("action", "pos", "reason", "args", "completed")) {
                    args[k] = obj.opt(k)
                }
            }

            GodotCommand(
                action = action,
                pos = posList,
                args = args,
                reason = reason
            )
        } catch (_: Throwable) {
            null
        }
    }
}
