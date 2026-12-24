package com.example.ai

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object BlockWorldRepository {
    private val _currentState = MutableStateFlow("")
    val currentState: StateFlow<String> = _currentState.asStateFlow()

    private val _currentDecision = MutableStateFlow("")
    val currentDecision: StateFlow<String> = _currentDecision.asStateFlow()

    private val _currentTask = MutableStateFlow("kumpulkan kayu dan bangun rumah")
    val currentTask: StateFlow<String> = _currentTask.asStateFlow()

    private val _isAiRunning = MutableStateFlow(false)
    val isAiRunning: StateFlow<Boolean> = _isAiRunning.asStateFlow()

    private val _decisionSeq = MutableStateFlow(0L)
    val decisionSeq: StateFlow<Long> = _decisionSeq.asStateFlow()

    private val _decisionHistory = MutableStateFlow<List<String>>(emptyList())
    val decisionHistory: StateFlow<List<String>> = _decisionHistory.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun updateState(state: String) {
        if (state.isNotBlank()) {
            _currentState.value = state
        }
    }

    fun updateDecision(decision: String) {
        if (decision.isNotBlank()) {
            _currentDecision.value = decision
            _decisionSeq.value = _decisionSeq.value + 1L
            val formatted = BlockWorldGameHelper.formatDecisionLog(decision)
            _decisionHistory.value = (_decisionHistory.value + formatted).takeLast(20)
        }
    }

    fun setTask(task: String) {
        _currentTask.value = task
    }

    fun setAiRunning(running: Boolean) {
        _isAiRunning.value = running
    }

    fun setError(error: String?) {
        _lastError.value = error
    }

    fun clear() {
        _isAiRunning.value = false
        _currentState.value = ""
        _currentDecision.value = ""
        _decisionHistory.value = emptyList()
        _lastError.value = null
    }
}
