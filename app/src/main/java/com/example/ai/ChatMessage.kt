package com.example.ai

data class ToolExecution(
    val tool: String,
    val args: String,
    val output: String
)

data class ChatMessage(
    val id: Long = System.currentTimeMillis(),
    val role: String,        // "user", "assistant", atau "tool"
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val attachmentName: String? = null,
    val attachmentContent: String? = null,
    val sources: List<String> = emptyList(),
    val shellOutput: String? = null,
    val webSources: List<WebSource>? = null,
    val fromCache: Boolean = false,
    val tokenCount: Int? = null,
    val tokensPerSecond: Float? = null,
    val thinkingText: String? = null,
    val toolExecutions: List<ToolExecution>? = null,
    val toolCallId: String? = null
)

