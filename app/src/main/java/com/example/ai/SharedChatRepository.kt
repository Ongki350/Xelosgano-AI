package com.example.ai

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

data class SharedMessage(
    val sender: String,
    val text: String,
    val timestamp: Long,
    val isAi: Boolean = false
)

object SharedChatRepository {
    private const val MAX_MESSAGES = 100

    val messages = MutableStateFlow<List<SharedMessage>>(emptyList())

    fun addMessage(msg: SharedMessage) {
        messages.update { current ->
            (current + msg).takeLast(MAX_MESSAGES)
        }
    }

    fun clearMessages() {
        messages.value = emptyList()
    }

    fun getMessages(): List<SharedMessage> {
        return messages.value
    }
}
