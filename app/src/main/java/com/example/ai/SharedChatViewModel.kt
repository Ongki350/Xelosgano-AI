package com.example.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SharedChatViewModel : ViewModel() {

    val messages = SharedChatRepository.messages

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun sendMessage(sender: String, text: String, llamaViewModel: LlamaViewModel) {
        val trimmedText = text.trim()
        if (trimmedText.isEmpty()) return
        val cleanSender = sender.trim().ifEmpty { "Anda" }

        SharedChatRepository.addMessage(
            SharedMessage(
                sender = cleanSender,
                text = trimmedText,
                timestamp = System.currentTimeMillis(),
                isAi = false
            )
        )

        viewModelScope.launch {
            _isSending.value = true
            _error.value = null
            try {
                val reply = llamaViewModel.generateForWeb(trimmedText)
                SharedChatRepository.addMessage(
                    SharedMessage(
                        sender = "AI",
                        text = reply.ifBlank { "(Model tidak menghasilkan teks)" },
                        timestamp = System.currentTimeMillis(),
                        isAi = true
                    )
                )
            } catch (t: Throwable) {
                val errMsg = t.message ?: "Gagal menghasilkan balasan AI"
                _error.value = errMsg
                SharedChatRepository.addMessage(
                    SharedMessage(
                        sender = "AI",
                        text = "Error: $errMsg",
                        timestamp = System.currentTimeMillis(),
                        isAi = true
                    )
                )
            } finally {
                _isSending.value = false
            }
        }
    }

    fun clearRoom() {
        SharedChatRepository.clearMessages()
        _error.value = null
    }

    fun clearError() {
        _error.value = null
    }
}
