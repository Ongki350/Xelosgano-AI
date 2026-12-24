package com.example.ai

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object OpenRouterRepository {
    private const val TAG = "OpenRouterRepo"
    private const val OPENROUTER_ENDPOINT = "https://openrouter.ai/api/v1/chat/completions"

    suspend fun generate(
        messages: List<ChatMessage>,
        apiKey: String,
        model: String = "google/gemini-flash-1.5:free",
        systemPrompt: String? = null
    ): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            throw IllegalArgumentException("API Key OpenRouter tidak boleh kosong.")
        }

        var connection: HttpURLConnection? = null
        try {
            val url = URL(OPENROUTER_ENDPOINT)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("HTTP-Referer", "https://github.com/glosgano/offline-ai")
                setRequestProperty("X-Title", "Xelosgano AI")
                connectTimeout = 30000
                readTimeout = 60000
                doOutput = true
                doInput = true
            }

            val isDirectCloudChat = !systemPrompt.isNullOrBlank() &&
                systemPrompt.contains("AKSES TERMUX & ALAT LINUX:") &&
                !systemPrompt.contains("Konteks Internet:")

            val effectiveSystemPrompt = if (isDirectCloudChat) {
                val lastUserQuery = messages.lastOrNull { it.role.equals("user", ignoreCase = true) }
                    ?.content
                    ?.trim()
                    .orEmpty()
                val isSearchFeedback = lastUserQuery.startsWith("Hasil pencarian", ignoreCase = true) ||
                    lastUserQuery.contains("Hasil pencarian internet untuk", ignoreCase = true) ||
                    lastUserQuery.contains("Batas maksimal 3 pencarian", ignoreCase = true)
                val webContext = if (lastUserQuery.isNotBlank() && !isSearchFeedback) {
                    runCatching {
                        when {
                            OfflineWebRepository.chatWebSearchActive -> {
                                WebSearchRepository.search(lastUserQuery).contextText
                            }
                            OfflineWebRepository.isEnabled() -> {
                                OfflineWebRepository.searchFormatted(lastUserQuery).contextText
                            }
                            else -> ""
                        }
                    }.getOrDefault("")
                } else {
                    ""
                }
                if (webContext.isNotBlank()) {
                    buildString {
                        append(systemPrompt)
                        append("\n\nKonteks Internet:\n")
                        append(webContext)
                        append("\n\nGunakan konteks internet berikut untuk menjawab pertanyaan user.")
                    }
                } else {
                    systemPrompt
                }
            } else {
                systemPrompt
            }

            val requestJson = JSONObject().apply {
                put("model", model.trim().ifEmpty { "google/gemini-flash-1.5:free" })
                val messagesArray = JSONArray().apply {
                    if (!effectiveSystemPrompt.isNullOrBlank()) {
                        put(JSONObject().apply {
                            put("role", "system")
                            put("content", effectiveSystemPrompt)
                        })
                    }
                    val recentMessages = messages.takeLast(12)
                    val emittedToolCallIds = mutableSetOf<String>()
                    for (msg in recentMessages) {
                        val lowerRole = msg.role.lowercase()
                        val fullContent = if (!msg.attachmentContent.isNullOrBlank()) {
                            "${msg.content}\n\n[Lampiran: ${msg.attachmentName ?: "File"}]\n${msg.attachmentContent}"
                        } else {
                            msg.content
                        }

                        if (lowerRole == "tool" && !msg.toolCallId.isNullOrBlank() && msg.toolCallId in emittedToolCallIds) {
                            put(JSONObject().apply {
                                put("role", "tool")
                                put("tool_call_id", msg.toolCallId)
                                put("content", fullContent.ifBlank { "{}" })
                            })
                        } else if (lowerRole == "assistant") {
                            val parsedTc = runCatching {
                                val trimmed = fullContent.trim()
                                if (trimmed.startsWith("{")) {
                                    val obj = JSONObject(trimmed)
                                    val arr = obj.optJSONArray("tool_calls")
                                    if (arr != null && arr.length() > 0) arr else null
                                } else {
                                    null
                                }
                            }.getOrNull()

                            if (parsedTc != null) {
                                for (i in 0 until parsedTc.length()) {
                                    val tcId = parsedTc.optJSONObject(i)?.optString("id", "").orEmpty()
                                    if (tcId.isNotBlank()) emittedToolCallIds.add(tcId)
                                }
                                put(JSONObject().apply {
                                    put("role", "assistant")
                                    put("content", JSONObject.NULL)
                                    put("tool_calls", parsedTc)
                                })
                            } else if (fullContent.isNotBlank()) {
                                put(JSONObject().apply {
                                    put("role", "assistant")
                                    put("content", fullContent)
                                })
                            }
                        } else if (fullContent.isNotBlank()) {
                            val roleStr = if (lowerRole == "system") "system" else "user"
                            put(JSONObject().apply {
                                put("role", roleStr)
                                put("content", fullContent)
                            })
                        }
                    }
                }
                put("messages", messagesArray)
            }

            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(requestJson.toString())
                writer.flush()
            }

            val responseCode = connection.responseCode
            val stream = if (responseCode in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream ?: connection.inputStream
            }

            val responseBody = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                reader.readText()
            }

            if (responseCode !in 200..299) {
                Log.e(TAG, "OpenRouter error HTTP $responseCode: $responseBody")
                val parsedError = try {
                    val errJson = JSONObject(responseBody)
                    if (errJson.has("error")) {
                        val errObj = errJson.optJSONObject("error")
                        errObj?.optString("message") ?: errJson.optString("error")
                    } else {
                        responseBody
                    }
                } catch (_: Throwable) {
                    responseBody
                }
                throw IllegalStateException("OpenRouter error ($responseCode): $parsedError")
            }

            val jsonObject = JSONObject(responseBody)
            val choices = jsonObject.optJSONArray("choices")
            if (choices != null && choices.length() > 0) {
                val firstChoice = choices.getJSONObject(0)
                val messageObj = firstChoice.optJSONObject("message")
                val toolCallsArr = messageObj?.optJSONArray("tool_calls")
                val content = messageObj?.optString("content").orEmpty()
                if (toolCallsArr != null && toolCallsArr.length() > 0) {
                    return@withContext JSONObject().apply {
                        put("tool_calls", toolCallsArr)
                    }.toString()
                }
                if (content.isNotBlank() && content != "null") {
                    return@withContext content
                }
            }

            return@withContext responseBody
        } catch (t: Throwable) {
            Log.e(TAG, "Gagal request ke OpenRouter", t)
            throw t
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun generate(
        prompt: String,
        apiKey: String,
        model: String = "google/gemini-flash-1.5:free",
        systemPrompt: String? = null
    ): String {
        return generate(
            messages = listOf(ChatMessage(role = "user", content = prompt)),
            apiKey = apiKey,
            model = model,
            systemPrompt = systemPrompt
        )
    }
}
