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
                setRequestProperty("X-Title", "Glosgano AI")
                connectTimeout = 30000
                readTimeout = 60000
                doOutput = true
                doInput = true
            }

            val requestJson = JSONObject().apply {
                put("model", model.trim().ifEmpty { "google/gemini-flash-1.5:free" })
                val messagesArray = JSONArray().apply {
                    if (!systemPrompt.isNullOrBlank()) {
                        put(JSONObject().apply {
                            put("role", "system")
                            put("content", systemPrompt)
                        })
                    }
                    val recentMessages = messages.takeLast(10)
                    for (msg in recentMessages) {
                        val roleStr = when (msg.role.lowercase()) {
                            "assistant" -> "assistant"
                            "system" -> "system"
                            else -> "user"
                        }
                        val fullContent = if (!msg.attachmentContent.isNullOrBlank()) {
                            "${msg.content}\n\n[Lampiran: ${msg.attachmentName ?: "File"}]\n${msg.attachmentContent}"
                        } else {
                            msg.content
                        }
                        if (fullContent.isNotBlank()) {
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
                val content = messageObj?.optString("content")
                if (!content.isNullOrBlank()) {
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
